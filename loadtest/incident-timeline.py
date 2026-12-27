#!/usr/bin/env python3
# Author: Jiho Kim <rlawlgh0813@gmail.com>
"""장애 실험 한 번의 기록을 5초 간격 시간표(JSON)로 정리한다. incident.sh 가 부른다.

사용: loadtest/incident-timeline.py <k6 CSV> <시작 시각(초)> <결과 JSON>
  - 사용자 쪽: k6 가 남긴 요청별 기록에서 평소 요청의 성공 수와 p95 응답 시간
  - 서버 쪽: Prometheus 에서 DB 연결 수, 처리 중인 요청 수, 경보가 켜진 시각
"""
import csv
import json
import os
import statistics
import sys
import urllib.parse
import urllib.request

STEP = 5
PROMETHEUS = os.environ.get("PROMETHEUS", "http://localhost:9090")
TOTAL_S = int(os.environ.get("TOTAL_S") or 240)
CRAWL_START_S = int(os.environ.get("CRAWL_START_S") or 60)
CRAWL_S = int(os.environ.get("CRAWL_S") or 60)
API = '{uri!~"/actuator.*|/healthz"}'
SERIES = {
    "db_active": "sum(hikaricp_connections_active)",
    "db_pending": "sum(hikaricp_connections_pending)",
    "db_max": "sum(hikaricp_connections_max)",
    "db_timeouts": "sum(hikaricp_connections_timeout_total)",
    "in_flight": "sum(http_server_requests_active_seconds_count)",
    "server_p95_s": f"histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{API}[30s])))",
    "server_5xx_per_s": 'sum(rate(http_server_requests_seconds_count{status=~"5.."}[30s]))',
    "outbox_pending": "sum(algolog_outbox_pending)",
    "scrape_up": 'up{job="algolog"}',
}


def prometheus(query, start, end):
    url = f"{PROMETHEUS}/api/v1/query_range?" + urllib.parse.urlencode(
        {"query": query, "start": start, "end": end, "step": STEP})
    with urllib.request.urlopen(url, timeout=30) as response:
        return json.load(response)["data"]["result"]


def p95(values):
    if not values:
        return None
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, int(len(ordered) * 0.95))]


def main(csv_path, start, out_path):
    start = int(start)
    buckets = [{"t": t, "sent": 0, "ok": 0, "durations": []} for t in range(0, TOTAL_S, STEP)]
    crawler = []
    with open(csv_path, newline="") as file:
        for row in csv.DictReader(file):
            if row["metric_name"] != "http_req_duration":
                continue
            duration_ms = float(row["metric_value"])
            if row["scenario"] == "crawler":
                crawler.append(duration_ms)
                continue
            if row["scenario"] != "normal":
                continue
            # 기록은 요청이 끝난 시각에 남는다. 보낸 시각으로 되돌려 그 칸에 넣는다.
            sent_at = int(row["timestamp"]) - duration_ms / 1000 - start
            index = int(sent_at // STEP)
            if 0 <= index < len(buckets):
                bucket = buckets[index]
                bucket["sent"] += 1
                if row["status"] in ("200", "201"):
                    bucket["ok"] += 1
                    bucket["durations"].append(duration_ms)

    timeline = []
    for bucket in buckets:
        timeline.append({
            "t": bucket["t"],
            "sent": bucket["sent"],
            "ok": bucket["ok"],
            "ok_rate": round(bucket["ok"] / bucket["sent"], 4) if bucket["sent"] else None,
            "p95_ms": round(p95(bucket["durations"]), 1) if bucket["durations"] else None,
        })

    server = {}
    for name, query in SERIES.items():
        result = prometheus(query, start, start + TOTAL_S)
        points = {int(float(ts)) - start: float(value) for ts, value in (result[0]["values"] if result else [])}
        server[name] = [round(points[t], 3) if t in points and points[t] == points[t] else None
                        for t in range(0, TOTAL_S, STEP)]

    alerts = {}
    for state in ("pending", "firing"):
        for series in prometheus(f'ALERTS{{alertstate="{state}"}}', start, start + TOTAL_S + 60):
            times = [int(float(ts)) - start for ts, _ in series["values"]]
            alerts.setdefault(series["metric"]["alertname"], {})[state] = {"from": times[0], "to": times[-1]}

    def phase(begin, end):
        rows = [b for b in buckets if begin <= b["t"] < end]
        sent = sum(b["sent"] for b in rows)
        ok = sum(b["ok"] for b in rows)
        durations = [d for b in rows for d in b["durations"]]
        return {"from": begin, "to": end, "sent": sent, "ok": ok,
                "ok_rate": round(ok / sent, 4) if sent else None,
                "median_ms": round(statistics.median(durations), 1) if durations else None,
                "p95_ms": round(p95(durations), 1) if durations else None}

    crawl_end = CRAWL_START_S + CRAWL_S
    # 회복: 크롤러가 멈춘 뒤, 그 칸부터 끝까지 모든 칸이 성공률 99% 이상이고 p95 가 1초 아래인 첫 칸
    recovered = None
    for i, row in enumerate(timeline):
        if row["t"] >= crawl_end and all(
                later["ok_rate"] is not None and later["ok_rate"] >= 0.99
                and later["p95_ms"] is not None and later["p95_ms"] < 1000
                for later in timeline[i:]):
            recovered = row["t"]
            break

    result = {
        "name": os.path.basename(out_path).removesuffix(".json"),
        "step_s": STEP,
        "crawl": {"from": CRAWL_START_S, "to": crawl_end,
                  "requests_done": len(crawler),
                  "median_ms": round(statistics.median(crawler), 1) if crawler else None},
        "phases": {"before": phase(0, CRAWL_START_S), "during": phase(CRAWL_START_S, crawl_end),
                   "after": phase(crawl_end, TOTAL_S)},
        "recovered_at": recovered,
        "alerts": alerts,
        "timeline": timeline,
        "server": server,
    }
    with open(out_path, "w") as file:
        json.dump(result, file, ensure_ascii=False, indent=1)
        file.write("\n")
    summary = {key: result[key] for key in ("crawl", "phases", "recovered_at", "alerts")}
    print(json.dumps(summary, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main(*sys.argv[1:4])
