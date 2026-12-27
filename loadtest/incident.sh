#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 장애 실험을 한 번 돌리고 시간순 기록을 남긴다. Prometheus 와 함께 떠 있어야 한다 (--profile obs).
# 사용: loadtest/incident.sh <결과 이름>   →  loadtest/results/<결과 이름>.json
#   요청 하나하나의 기록(CSV)과 장애 중의 MySQL 실행 목록은 build/incident/ 에 둔다 (저장소에 올리지 않는다).
set -euo pipefail
cd "$(dirname "$0")"
NAME="${1:?결과 이름이 필요합니다 (예: 5-incident-before)}"
CRAWL_START_S="${CRAWL_START_S:-60}"
OUT="../build/incident"
mkdir -p results "$OUT"

running_queries() {
  docker exec algolog-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "select count(*) from information_schema.processlist where command = \"Query\" and id <> connection_id()"' 2>/dev/null
}
until [ "$(running_queries)" = "0" ]; do
  sleep 2
done

NETWORK="$(docker inspect -f '{{range $name, $_ := .NetworkSettings.Networks}}{{$name}}{{end}}' algolog-app)"
START="$(date +%s)"

# 장애가 시작되고 30초 뒤에 MySQL 이 실행 중인 쿼리를 한 번 적어 둔다 (원인을 확인할 때 본다)
(
  sleep $((CRAWL_START_S + 30))
  docker exec algolog-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "select time as seconds, state, concat(left(info, 60), \" ... \", right(info, 110)) as query from information_schema.processlist where command = \"Query\" and id <> connection_id() order by time desc"' \
    > "$OUT/$NAME-processlist.txt" 2>/dev/null || true
) &

docker run --rm --network "$NETWORK" -u "$(id -u):$(id -g)" --cpuset-cpus "${K6_CPUS:-8-11}" \
  -v "$PWD":/loadtest -v "$(cd "$OUT" && pwd)":/out -w /loadtest \
  -e BASE_URL="${BASE_URL:-http://app:8080}" -e CRAWL_START_S="$CRAWL_START_S" \
  -e RATE="${RATE:-}" -e TOTAL_S="${TOTAL_S:-}" -e CRAWL_S="${CRAWL_S:-}" -e CRAWLERS="${CRAWLERS:-}" \
  grafana/k6 run --quiet --out "csv=/out/$NAME.csv" incident.js > "$OUT/$NAME-k6.log" 2>&1 || true
wait

python3 incident-timeline.py "$OUT/$NAME.csv" "$START" "results/$NAME.json"
