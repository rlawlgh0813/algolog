#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 서버 크기(코어 하나 · 메모리 2 GiB)로 묶은 상자 안에서, GitHub 의 main 을 새로 받아 deploy/up.sh 를 처음부터 돌려 본다.
# 서버를 만들기 전에 "이 크기에 들어가는가, 첫 부팅이 얼마나 걸리는가" 를 노트북에서 확인하는 용도다.
#   deploy/dry-run.sh            결과: build/dry-run/summary.txt (약 15분)
#
# 상자 = Docker 안의 Docker. 안쪽 컨테이너가 쓰는 메모리와 CPU 가 모두 바깥 상자의 한도에 합쳐 잡힌다.
# 실제 서버와 다른 점 (docs/deploy.md 의 표에도 적는다):
#   - apt 설치와 스왑 만들기(deploy/first-boot.sh 앞부분)는 돌리지 않는다.
#   - 노트북 스왑이 차 있으면 상자는 스왑을 못 쓴다. 서버는 스왑 2 GB 가 있으니 서버보다 빡빡한 조건이다.
#   - CPU 는 노트북 코어 하나다. Azure 의 vCPU 와 속도가 같지 않다.
set -uo pipefail
cd "$(dirname "$0")/.."

N=algolog-dry-run
CORE="${CORE:-4}"   # 묶어 둘 코어 번호. 성능 · 효율 코어가 섞인 CPU 에서는 효율 코어 하나를 고른다.
OUT=build/dry-run
SIM='-e COMPOSE_FILE=/opt/algolog/docker-compose.yml:/sim.yml'
mkdir -p "$OUT"

cg() { docker exec $N cat "/sys/fs/cgroup/$1" 2>/dev/null; }
cpu_s() { cg cpu.stat | awk '/^usage_usec/ {printf "%.1f", $2/1e6}'; }
mem_line() { # 전체 / 프로그램이 쥔 것(anon) / 파일 캐시, 그리고 한도에 닿은 횟수(max) · 메모리 부족으로 죽인 횟수(oom_kill)
  local cur anon file
  cur=$(cg memory.current); anon=$(cg memory.stat | awk '/^anon /{print $2}'); file=$(cg memory.stat | awk '/^file /{print $2}')
  echo "mem current=$((cur/1048576))MiB anon=$((anon/1048576))MiB file=$((file/1048576))MiB events: $(cg memory.events | tr '\n' ' ')"
}
stats() { docker exec $N docker stats --no-stream --format '{{.Name}}\t{{.MemUsage}}\t{{.CPUPerc}}'; }
idle_cpu() { # $1 초 동안 상자 전체가 쓴 CPU 비율 (코어 하나 = 100%)
  local a b; a=$(cpu_s); sleep "$1"; b=$(cpu_s)
  awk -v a="$a" -v b="$b" -v s="$1" 'BEGIN{printf "%.1f%%\n", (b-a)/s*100}'
}

{
echo "== start $(date '+%F %T') core=$CORE"
docker run -d --name $N --privileged --memory=2g --memory-swap=4g --cpuset-cpus="$CORE" docker:dind >/dev/null || exit 1
for _ in $(seq 120); do docker exec $N docker info >/dev/null 2>&1 && break; sleep 1; done
docker exec $N apk add --no-cache -q git bash curl openssl python3
# 서버에서는 JVM 이 메모리 2 GiB 를 보고 힙 상한을 잡는다. 상자 안에서는 노트북 메모리가 보이므로 앱에만 한도를 적어 같게 맞춘다.
docker exec $N sh -c 'printf "services:\n  app:\n    mem_limit: 1900m\n" > /sim.yml'

t0=$(date +%s); c0=$(cpu_s)
docker exec $N bash -c 'git clone -q https://github.com/rlawlgh0813/algolog.git /opt/algolog && cd /opt/algolog && git log --oneline -1' > "$OUT/up.log" 2>&1
# deploy/first-boot.sh 와 같은 다시 시도: 세 번까지
rc=1; tries=0
for _ in 1 2 3; do
  tries=$((tries+1))
  if docker exec $SIM $N bash -c 'cd /opt/algolog && deploy/up.sh' >> "$OUT/up.log" 2>&1; then rc=0; break; fi
  echo "-- try $tries failed: $(tr '\r' '\n' < "$OUT/up.log" | grep -a 'failed\|rror' | tail -1 | cut -c1-200)"
  sleep 30
done
t1=$(date +%s); c1=$(cpu_s)
echo "== first boot: rc=$rc tries=$tries wall=$((t1-t0))s cpu=$(awk -v a="$c0" -v b="$c1" 'BEGIN{printf "%.0f", b-a}')s commit=$(head -1 "$OUT/up.log")"
echo "peak=$(( $(cg memory.peak) / 1048576 ))MiB"; mem_line; stats

if [ "$rc" = 0 ]; then
  echo "== smoke"
  docker exec $N bash -c 'cd /opt/algolog && BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh' > "$OUT/smoke.log" 2>&1 && echo "SMOKE OK" || echo "SMOKE FAILED"

  echo "== idle (60 s settle, then 180 s)"
  sleep 60; echo "idle cpu: $(idle_cpu 180)"; mem_line; stats

  echo "== + prometheus (90 s settle, then 180 s)"
  docker exec $SIM $N bash -c 'cd /opt/algolog && docker compose --profile obs up -d prometheus' > "$OUT/prometheus.log" 2>&1; echo "rc=$?"
  sleep 90; echo "idle cpu: $(idle_cpu 180)"; mem_line; stats
  echo "scrape: $(docker exec $N curl -s 'http://localhost:9090/api/v1/query?query=up' | cut -c1-200)"
  echo "peak=$(( $(cg memory.peak) / 1048576 ))MiB"
fi

docker rm -fv $N >/dev/null
echo "== end $(date '+%F %T')"
[ "$rc" = 0 ]
} > "$OUT/summary.txt" 2>&1
