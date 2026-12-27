#!/usr/bin/env python3
# Author: Jiho Kim <rlawlgh0813@gmail.com>
"""장애 실험의 시간표(incident-timeline.py 의 결과)를 고치기 전 · 뒤로 나란히 그린다 (SVG).

사용: loadtest/incident-chart.py <앞 결과들> <뒤 결과들> <그림>
      결과 자리에 a.json,b.json,c.json 처럼 여러 개를 주면 시각마다 중앙값을 선으로, 최소~최대를 띠로 그린다.
"""
import json
import math
import statistics
import sys

LINE, BAND, ALERT, INK, MUTED, GRID, CRAWL = "#1c5fb0", "#86b6f0", "#b3261e", "#191919", "#666666", "#e3e3e3", "#f1f1f1"
HALO = 'stroke="#ffffff" stroke-width="4" paint-order="stroke"'
FONT = "font-family=\"'Noto Sans KR','Apple SD Gothic Neo','Malgun Gothic',sans-serif\""
LEFT, TOP, PANEL_W, PANEL_H, COL_GAP, ROW_GAP = 86, 92, 440, 118, 78, 62


def seconds(ms):
    return f"{ms / 1000:.3g}초" if ms >= 1000 else f"{ms:.0f} ms"


ROWS = [
    # 제목, 값 꺼내기, 눈금 (값, 글자), 로그 눈금 여부, 장애 중 요약 글자
    ("평소 요청 성공률", lambda run, i: None if run["timeline"][i]["ok_rate"] is None else run["timeline"][i]["ok_rate"] * 100,
     [(0, "0%"), (50, "50%"), (100, "100%")], False,
     lambda runs: f"장애 중 {statistics.median(r['phases']['during']['ok_rate'] for r in runs) * 100:.0f}% 성공"),
    ("평소 요청 p95 응답 시간 (성공한 요청)", lambda run, i: run["timeline"][i]["p95_ms"],
     [(10, "10 ms"), (100, "100 ms"), (1000, "1초"), (10000, "10초")], True,
     lambda runs: f"장애 중 p95 {seconds(statistics.median(r['phases']['during']['p95_ms'] for r in runs))}"),
    ("DB 연결을 기다리는 요청 수", lambda run, i: run["server"]["db_pending"][i],
     [(0, "0"), (100, "100"), (200, "200")], False,
     lambda runs: f"최대 {statistics.median(max(v for v in r['server']['db_pending'] if v is not None) for r in runs):.0f}개"),
]
# 경보를 어느 줄에 표시할지
ALERT_ROW = {"응답_느림": 1, "DB_연결_대기": 2}


def panel(runs, row_index, x0, y0):
    title, pick, ticks, log, summary = ROWS[row_index]
    lo, hi = ticks[0][0], ticks[-1][0]
    total = runs[0]["step_s"] * len(runs[0]["timeline"])
    crawl = runs[0]["crawl"]

    def x(t):
        return x0 + t / total * PANEL_W

    def y(value):
        if log:
            ratio = (math.log10(min(max(value, lo), hi)) - math.log10(lo)) / (math.log10(hi) - math.log10(lo))
        else:
            ratio = (min(max(value, lo), hi) - lo) / (hi - lo)
        return y0 + PANEL_H - ratio * PANEL_H

    out = [f'<rect x="{x(crawl["from"]):.1f}" y="{y0}" width="{x(crawl["to"]) - x(crawl["from"]):.1f}" height="{PANEL_H}" fill="{CRAWL}"/>']
    for value, label in ticks:
        out.append(f'<line x1="{x0}" y1="{y(value):.1f}" x2="{x0 + PANEL_W}" y2="{y(value):.1f}" stroke="{GRID}"/>')
        if x0 == LEFT:
            out.append(f'<text x="{x0 - 8}" y="{y(value) + 4:.1f}" font-size="11" fill="{MUTED}" text-anchor="end" {FONT}>{label}</text>')

    points = []
    for i, bucket in enumerate(runs[0]["timeline"]):
        values = [v for v in (pick(run, i) for run in runs) if v is not None]
        if values:
            # 5초 칸의 가운데에 찍는다
            points.append((x(bucket["t"] + runs[0]["step_s"] / 2), y(min(values)), y(statistics.median(values)), y(max(values))))
    band = " ".join(f"{px:.1f},{top:.1f}" for px, _, _, top in points) + " " + " ".join(f"{px:.1f},{low:.1f}" for px, low, _, _ in reversed(points))
    out.append(f'<polygon points="{band}" fill="{BAND}" fill-opacity="0.45"/>')
    out.append(f'<polyline points="{" ".join(f"{px:.1f},{mid:.1f}" for px, _, mid, _ in points)}" fill="none" stroke="{LINE}" stroke-width="2" stroke-linejoin="round"/>')

    # 경보가 켜진 시각 (세 번의 중앙값). 켜지지 않았으면 그리지 않는다.
    for name, row in ALERT_ROW.items():
        fired = [run["alerts"].get(name, {}).get("firing", {}).get("from") for run in runs]
        if row == row_index and all(t is not None for t in fired):
            t = statistics.median(fired)
            out.append(f'<line x1="{x(t):.1f}" y1="{y0}" x2="{x(t):.1f}" y2="{y0 + PANEL_H}" stroke="{ALERT}" stroke-width="1.5" stroke-dasharray="4 3"/>')
            # 글자가 값의 선과 겹치지 않게, 장애 구간의 뒤쪽 절반에서 켜졌으면 선의 왼쪽에 적는다
            late = t > (crawl["from"] + crawl["to"]) / 2
            out.append(f'<text x="{x(t) + (-6 if late else 6):.1f}" y="{y0 + PANEL_H / 2 + 4:.1f}" font-size="11" fill="{INK}" '
                       f'text-anchor="{"end" if late else "start"}" {HALO} {FONT}>+{t - crawl["from"]:.0f}초</text>')
    out.append(f'<text x="{x0 + PANEL_W}" y="{y0 - 8}" font-size="12" fill="{INK}" text-anchor="end" {FONT}>{summary(runs)}</text>')
    return out


def main(before_paths, after_paths, out_path):
    columns = [("고치기 전", [json.load(open(p)) for p in before_paths.split(",")]),
               ("고친 뒤", [json.load(open(p)) for p in after_paths.split(",")])]
    width = LEFT + 2 * PANEL_W + COL_GAP + 30
    height = TOP + len(ROWS) * (PANEL_H + ROW_GAP) + 26
    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width}" height="{height}">',
           f'<rect width="{width}" height="{height}" fill="#ffffff"/>']
    for c, (label, runs) in enumerate(columns):
        x0 = LEFT + c * (PANEL_W + COL_GAP)
        total = runs[0]["step_s"] * len(runs[0]["timeline"])
        crawl = runs[0]["crawl"]
        svg.append(f'<text x="{x0}" y="34" font-size="16" font-weight="700" fill="{INK}" {FONT}>{label}</text>')
        crawl_x = x0 + (crawl["from"] + crawl["to"]) / 2 / total * PANEL_W
        svg.append(f'<text x="{crawl_x:.1f}" y="{TOP - 8}" font-size="11" fill="{MUTED}" text-anchor="middle" {FONT}>깊은 쪽 요청이 몰린 1분</text>')
        for r in range(len(ROWS)):
            y0 = TOP + r * (PANEL_H + ROW_GAP)
            if c == 0:
                svg.append(f'<text x="{LEFT}" y="{y0 - 26 if r else 60}" font-size="13" font-weight="700" fill="{INK}" {FONT}>{ROWS[r][0]}</text>')
            svg += panel(runs, r, x0, y0)
        axis_y = TOP + len(ROWS) * (PANEL_H + ROW_GAP) - ROW_GAP + 16
        for t in range(0, total + 1, 60):
            svg.append(f'<text x="{x0 + t / total * PANEL_W:.1f}" y="{axis_y}" font-size="11" fill="{MUTED}" text-anchor="middle" {FONT}>{"시작" if t == 0 else f"{t // 60}분"}</text>')
    runs = columns[0][1]
    note = (f"풀이 10만 건 · 평소 요청 1초에 {round(runs[0]['phases']['before']['sent'] / runs[0]['crawl']['from'])}건 · "
            f"깊은 쪽 요청 동시 20개 · 앱과 MySQL 각각 CPU 1개 · DB 연결 최대 10개 · "
            f"{len(runs)}번 잰 중앙값 (띠는 최소~최대)")
    svg.append(f'<line x1="{LEFT}" y1="{height - 16}" x2="{LEFT + 26}" y2="{height - 16}" stroke="{ALERT}" stroke-width="1.5" stroke-dasharray="4 3"/>')
    svg.append(f'<text x="{LEFT + 34}" y="{height - 12}" font-size="11" fill="{INK}" {FONT}>경보가 켜진 때 (장애 시작부터)</text>')
    svg.append(f'<text x="{width - 30}" y="{height - 12}" font-size="11" fill="{MUTED}" text-anchor="end" {FONT}>{note}</text>')
    svg.append("</svg>")
    open(out_path, "w").write("\n".join(svg) + "\n")


if __name__ == "__main__":
    main(*sys.argv[1:4])
