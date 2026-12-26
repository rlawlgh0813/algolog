#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 캐시 켠 앱(app)과 끈 앱(app-nocache)을 번갈아 잰다. 먼저 docker-compose.ab.yml 까지 넣어 두 앱을 띄운다.
#   loadtest/ab.sh   →  results/3-cache-on-rep<N>.json, results/3-cache-off-rep<N>.json, results/3-*-deep.json
set -euo pipefail
cd "$(dirname "$0")"
QUICK=public_latest,public_filtered,problem_public,my_records
ON=http://app:8080
OFF=http://app-nocache:8080

run() {  # run <결과 이름> <주소> <장면>
  echo "start $1 $(date +%s)"
  SCENES="$3" BASE_URL="$2" ./run.sh "$1"
}

# 예열: 두 앱에 동시에 부하를 걸어 JIT 컴파일을 끝낸다. 값은 버리고, 수렴했는지 보려고 화면에만 남긴다.
for round in $(seq "${WARMUP_ROUNDS:-4}"); do
  run "warmup-on" "$ON" "$QUICK" &
  run "warmup-off" "$OFF" "$QUICK" &
  wait
done
rm -f results/warmup-on.json results/warmup-off.json
docker exec algolog-redis redis-cli config resetstat > /dev/null   # 예열 중의 캐시 적중 횟수는 지운다

# 측정: 번갈아, 회차마다 순서를 바꾼다 (켬-끔, 끔-켬, ...)
for rep in $(seq "${REPS:-3}"); do
  if [ $((rep % 2)) -eq 1 ]; then
    run "3-cache-on-rep$rep" "$ON" "$QUICK"
    run "3-cache-off-rep$rep" "$OFF" "$QUICK"
  else
    run "3-cache-off-rep$rep" "$OFF" "$QUICK"
    run "3-cache-on-rep$rep" "$ON" "$QUICK"
  fi
done

# 측정하는 동안 Redis 에서 값을 찾은 횟수(hits)와 못 찾아 DB 에서 센 횟수(misses)
docker exec algolog-redis redis-cli info stats | grep -E 'keyspace_(hits|misses)'

# 깊은 쪽은 20초 넘는 쿼리를 남기므로 맨 끝에 한 번씩 잰다
run "3-cache-on-deep" "$ON" public_deep_page
run "3-cache-off-deep" "$OFF" public_deep_page
echo "done $(date +%s)"
