#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 통계를 Kafka 로 보내는 앱(app)과 저장 트랜잭션 안에서 바로 더하는 앱(app-sync)에 풀이 등록 부하를 번갈아 건다.
# 먼저 docker-compose.limits.yml 과 docker-compose.stats-ab.yml 까지 넣어 두 앱을 띄운다.
#   loadtest/stats-ab.sh  →  results/4-stats-{kafka,sync}-{hot,spread}-rep<N>.json
#   hot(create_hot): 풀이 등록이 문제 5개에 몰림, spread(create_spread): 문제 2,000개에 고르게 퍼짐
set -euo pipefail
cd "$(dirname "$0")"
KAFKA=http://app:8080
SYNC=http://app-sync:8080

# 통계가 밀린 정도를 가벼운 쿼리로 본다: "풀이 수 − 통계에 반영된 풀이 수" 와 "아직 Kafka 로 안 보낸 이벤트 수"
lag() {
  docker exec -i algolog-mysql sh -c 'mysql -N -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" 2>/dev/null' <<'SQL'
SELECT (SELECT COUNT(*) FROM solution_records) - (SELECT COALESCE(SUM(total_count), 0) FROM problem_stats),
       (SELECT COUNT(*) FROM outbox_events);
SQL
}

run() {  # run <결과 이름> <주소> <장면>
  echo "start $1 $(date +%s)"
  SCENES="$3" BASE_URL="$2" ./run.sh "$1"
  # 부하가 끝난 순간 통계가 얼마나 밀려 있는지 남기고, 다 따라잡은 뒤에 다음 측정으로 넘어간다.
  local end behind outbox
  end=$(date +%s%3N)
  read -r behind outbox <<< "$(lag)"
  echo "backlog $1 behind=$behind outbox=$outbox"
  until read -r behind outbox <<< "$(lag)" && [ "$behind" = 0 ] && [ "$outbox" = 0 ]; do
    sleep 0.2
  done
  echo "settled $1 $(( $(date +%s%3N) - end ))ms mismatched=$(./stats-check.sh | tail -1 | cut -f4)"
}

# 예열: 두 앱에 동시에 부하를 걸어 JIT 컴파일을 끝낸다. 값은 버린다.
for round in $(seq "${WARMUP_ROUNDS:-8}"); do
  run warmup-kafka "$KAFKA" create_spread &
  run warmup-sync "$SYNC" create_spread &
  wait
done
rm -f results/warmup-kafka.json results/warmup-sync.json

# 측정: 번갈아, 회차마다 순서를 바꾼다
for rep in $(seq "${REPS:-3}"); do
  for name in hot spread; do
    if [ $((rep % 2)) -eq 1 ]; then
      run "4-stats-kafka-$name-rep$rep" "$KAFKA" "create_$name"
      run "4-stats-sync-$name-rep$rep" "$SYNC" "create_$name"
    else
      run "4-stats-sync-$name-rep$rep" "$SYNC" "create_$name"
      run "4-stats-kafka-$name-rep$rep" "$KAFKA" "create_$name"
    fi
  done
done
echo "done $(date +%s)"
