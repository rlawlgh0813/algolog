#!/usr/bin/env python3
# Author: Jiho Kim <rlawlgh0813@gmail.com>
"""부하 시험 결과 두 개를 전후 비교 그림(SVG)으로 만든다.

사용: loadtest/chart.py results/1-before.json results/2-after.json ../docs/images/loadtest-before-after.svg
      loadtest/chart.py <앞 결과> <뒤 결과> <그림> "캐시 끔" "캐시 켬"   (범례 이름을 바꿀 때)
      loadtest/chart.py <앞 결과> <뒤 결과> <그림> "앞" "뒤" "풀이 62만 건"   (아래 설명의 데이터 크기를 바꿀 때)
      결과 자리에 a.json,b.json,c.json 처럼 여러 개를 주면 장면별 중앙값을 그린다.
"""
import json
import math
import statistics
import sys

LABELS = {
    "public_latest": "공개 풀이 최신순",
    "public_filtered": "공개 풀이 조건 검색",
    "problem_public": "문제별 공개 풀이",
    "my_records": "내 풀이 목록",
    "public_deep_page": "공개 풀이 3,000번째 쪽",
    "create_hot": "풀이 등록 (문제 5개에 몰림)",
    "create_spread": "풀이 등록 (문제 2,000개에 고르게)",
}
BEFORE, AFTER, INK, MUTED, GRID = "#86b6f0", "#1c5fb0", "#191919", "#666666", "#e3e3e3"
# 값 글자가 눈금선 위에 놓여도 읽히게 하는 흰 테두리
HALO = 'stroke="#ffffff" stroke-width="4" paint-order="stroke"'
FONT = "font-family=\"'Noto Sans KR','Apple SD Gothic Neo','Malgun Gothic',sans-serif\""


def fmt(value, unit):
    if unit == "ms":
        return f"{value / 1000:.3g}초" if value >= 1000 else f"{value:.0f} ms"
    return f"{value:,.0f}건/초" if value >= 1000 else f"{value:.3g}건/초"


def panel(rows, key, unit, title, x0, width, top):
    """로그 눈금 위에 고치기 전 · 뒤 점을 줄마다 하나씩 놓는다."""
    values = [r[key] for pair in rows for r in pair]
    lo = 10 ** math.floor(math.log10(min(values)))
    hi = 10 ** math.ceil(math.log10(max(values)))

    def x(value):
        return x0 + (math.log10(max(value, lo)) - math.log10(lo)) / (math.log10(hi) - math.log10(lo)) * width

    out = [f'<text x="{x0}" y="{top - 34}" font-size="15" font-weight="700" fill="{INK}" {FONT}>{title}</text>']
    bottom = top + len(rows) * 46
    tick = lo
    while tick <= hi:
        out.append(f'<line x1="{x(tick):.1f}" y1="{top - 12}" x2="{x(tick):.1f}" y2="{bottom - 20}" stroke="{GRID}"/>')
        out.append(f'<text x="{x(tick):.1f}" y="{bottom - 2}" font-size="11" fill="{MUTED}" text-anchor="middle" {FONT}>{fmt(tick, unit)}</text>')
        tick *= 10
    for i, (before, after) in enumerate(rows):
        y = top + i * 46 + 6
        xb, xa = x(before[key]), x(after[key])
        out.append(f'<line x1="{xb:.1f}" y1="{y}" x2="{xa:.1f}" y2="{y}" stroke="{BEFORE}" stroke-width="2"/>')
        out.append(f'<circle cx="{xb:.1f}" cy="{y}" r="6" fill="{BEFORE}" stroke="#ffffff" stroke-width="2"/>')
        out.append(f'<circle cx="{xa:.1f}" cy="{y}" r="6" fill="{AFTER}" stroke="#ffffff" stroke-width="2"/>')
        # 값 글자는 점의 바깥쪽에 둔다
        left, right = (xa, xb) if xa < xb else (xb, xa)
        left_value, right_value = (after, before) if xa < xb else (before, after)
        # 차이가 5% 안이면 같은 값으로 보고 한 번만 적는다 (반복 측정의 흔들림보다 작다)
        if abs(before[key] - after[key]) <= 0.05 * max(before[key], after[key]):
            out.append(f'<text x="{right + 11:.1f}" y="{y + 4}" font-size="12" fill="{INK}" {HALO} {FONT}>{fmt(after[key], unit)} 그대로</text>')
            continue
        out.append(f'<text x="{left - 11:.1f}" y="{y + 4}" font-size="12" fill="{INK}" {HALO} text-anchor="end" {FONT}>{fmt(left_value[key], unit)}</text>')
        out.append(f'<text x="{right + 11:.1f}" y="{y + 4}" font-size="12" fill="{INK}" {HALO} {FONT}>{fmt(right_value[key], unit)}</text>')
    return out


def load(paths):
    """결과 파일 여러 개를 장면별로 모아, 값마다 중앙값을 낸다. 하나만 주면 그 값 그대로다."""
    runs = [json.load(open(path)) for path in paths.split(",")]
    by_scene = {}
    for run in runs:
        for row in run["rows"]:
            by_scene.setdefault(row["scene"], []).append(row)
    rows = {
        scene: {key: statistics.median(r[key] for r in group) for key in ("rps", "p95_ms", "failed_rate")}
        for scene, group in by_scene.items()
    }
    return rows, runs[0], max(len(group) for group in by_scene.values())


def main(before_path, after_path, out_path, before_label="고치기 전", after_label="고친 뒤", data_note="풀이 10만 건"):
    before, _, _ = load(before_path)
    after, meta, repeats = load(after_path)
    note = f" · {repeats}번 잰 중앙값" if repeats > 1 else ""
    scenes = [s for s in LABELS if s in before and s in after]
    rows = [(before[s], after[s]) for s in scenes]

    width, top = 1080, 70
    height = top + len(rows) * 46 + 64
    svg = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width}" height="{height}">',
        f'<rect width="{width}" height="{height}" fill="#ffffff"/>',
    ]
    for i, scene in enumerate(scenes):
        y = top + i * 46 + 6
        svg.append(f'<text x="24" y="{y + 4}" font-size="13" fill="{INK}" {FONT}>{LABELS[scene]}</text>')
        failed = before[scene]["failed_rate"]
        if failed > 0:
            svg.append(f'<text x="24" y="{y + 20}" font-size="11" fill="{MUTED}" {FONT}>{before_label} 실패 {failed * 100:.3g}%</text>')
    svg += panel(rows, "p95_ms", "ms", "응답 시간 p95 (왼쪽일수록 빠름)", 290, 280, top)
    svg += panel(rows, "rps", "rps", "처리량 (오른쪽일수록 많음)", 720, 250, top)
    legend_y = height - 22
    svg.append(f'<circle cx="30" cy="{legend_y - 4}" r="6" fill="{BEFORE}"/><text x="42" y="{legend_y}" font-size="12" fill="{INK}" {FONT}>{before_label}</text>')
    svg.append(f'<circle cx="112" cy="{legend_y - 4}" r="6" fill="{AFTER}"/><text x="124" y="{legend_y}" font-size="12" fill="{INK}" {FONT}>{after_label}</text>')
    svg.append(f'<text x="{width - 24}" y="{legend_y}" font-size="11" fill="{MUTED}" text-anchor="end" {FONT}>{data_note} · 동시 사용자 {meta["vus"]}명 · 장면마다 {meta["duration_s"]}초 · 앱과 MySQL 각각 CPU 1개 · 메모리 1 GB{note} · 눈금은 10배 간격</text>')
    svg.append("</svg>")
    open(out_path, "w").write("\n".join(svg) + "\n")


if __name__ == "__main__":
    main(*sys.argv[1:7])
