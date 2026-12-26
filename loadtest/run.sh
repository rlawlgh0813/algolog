#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 사용: loadtest/run.sh <결과 이름>   →  loadtest/results/<결과 이름>.json
set -euo pipefail
cd "$(dirname "$0")"
NAME="${1:?결과 이름이 필요합니다 (예: before)}"
mkdir -p results

NETWORK="$(docker inspect -f '{{range $name, $_ := .NetworkSettings.Networks}}{{$name}}{{end}}' algolog-app)"

docker run --rm --network "$NETWORK" -u "$(id -u):$(id -g)" \
  -v "$PWD":/loadtest -w /loadtest \
  -e BASE_URL="${BASE_URL:-http://app:8080}" -e RESULT_NAME="$NAME" \
  -e VUS="${VUS:-20}" -e DURATION="${DURATION:-30s}" \
  grafana/k6 run --quiet read.js
