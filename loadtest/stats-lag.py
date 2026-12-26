#!/usr/bin/env python3
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 풀이 등록 응답을 받은 때부터 그 풀이가 문제 통계에 보일 때까지 걸린 시간을 잰다.
#   loadtest/stats-lag.py [횟수]      기본 200번, BASE_URL 기본 http://localhost:8080
import http.client
import json
import os
import random
import statistics
import sys
import time
import urllib.parse

base = urllib.parse.urlparse(os.environ.get("BASE_URL", "http://localhost:8080"))
count = int(sys.argv[1]) if len(sys.argv) > 1 else 200
problem_id = int(os.environ.get("PROBLEM_ID", "1"))
conn = http.client.HTTPConnection(base.hostname, base.port, timeout=10)


def call(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    conn.request(method, path, json.dumps(body) if body is not None else None, headers)
    response = conn.getresponse()
    data = response.read()
    return response.status, json.loads(data) if data else None


def total():
    return call("GET", f"/api/problems/{problem_id}/stats")[1]["totalCount"]


status, login = call("POST", "/api/auth/login",
                     {"email": "loadtest@loadtest.example", "password": "password1234"})
assert status == 200, f"login {status}"
token = login["accessToken"]

lags = []
for i in range(count):
    # 보내는 쪽이 일정한 간격으로 도므로, 등록 시점이 그 간격의 어디에나 고르게 오도록 쉬는 시간을 흩는다.
    time.sleep(random.uniform(0, 0.4))
    before = total()
    status, _ = call("POST", "/api/solution-records",
                     {"problemId": problem_id, "title": "loadtest-write", "solvingStatus": "SOLVED",
                      "reviewNeeded": False, "visibility": "PRIVATE"}, token)
    assert status == 201, f"create {status}"
    start = time.perf_counter()
    while total() <= before:
        if time.perf_counter() - start > 30:
            sys.exit(f"{i + 1}번째 풀이가 30초 안에 통계에 보이지 않음")
    lags.append((time.perf_counter() - start) * 1000)

lags.sort()
print(json.dumps({
    "samples": count,
    "med_ms": round(statistics.median(lags), 1),
    "p95_ms": round(lags[int(count * 0.95) - 1], 1),
    "max_ms": round(lags[-1], 1),
    "min_ms": round(lags[0], 1),
}))
