#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 사용: loadtest/run.sh <결과 이름>   →  loadtest/results/<결과 이름>.json
#   일부 장면만: SCENES=public_latest,public_filtered loadtest/run.sh <결과 이름>
#   다른 앱에:   BASE_URL=http://app-nocache:8080 loadtest/run.sh <결과 이름>
#   풀이 등록:   SCENES=create_hot loadtest/run.sh <결과 이름>
set -euo pipefail
cd "$(dirname "$0")"
NAME="${1:?결과 이름이 필요합니다 (예: before)}"
mkdir -p results

# 앞선 측정이 남긴 쿼리가 끝날 때까지 기다린다. 남은 쿼리가 MySQL CPU 를 쓰면 첫 장면이 느리게 나온다.
running_queries() {
  docker exec algolog-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "select count(*) from information_schema.processlist where command = \"Query\" and id <> connection_id()"' 2>/dev/null
}
until [ "$(running_queries)" = "0" ]; do
  sleep 2
done

NETWORK="$(docker inspect -f '{{range $name, $_ := .NetworkSettings.Networks}}{{$name}}{{end}}' algolog-app)"

# 부하를 만드는 쪽은 앱 · DB 와 다른 코어에서 돈다 (기본 8~11)
docker run --rm --network "$NETWORK" -u "$(id -u):$(id -g)" --cpuset-cpus "${K6_CPUS:-8-11}" \
  -v "$PWD":/loadtest -w /loadtest \
  -e BASE_URL="${BASE_URL:-http://app:8080}" -e RESULT_NAME="$NAME" \
  -e VUS="${VUS:-20}" -e DURATION="${DURATION:-30s}" -e SCENES="${SCENES:-}" \
  grafana/k6 run --quiet scenes.js
