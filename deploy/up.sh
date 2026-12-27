#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 서버에서 앱, MySQL, Redis, Kafka 를 올린다. 새 코드를 받은 뒤 다시 실행하면 새 이미지로 바꿔 올린다.
#   처음:   deploy/up.sh
#   갱신:   git pull && deploy/up.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  # 비밀값은 서버에서 한 번 만든다. 저장소와 이미지에는 들어가지 않는다.
  umask 077
  cat > .env <<ENV
MYSQL_USER=algolog
MYSQL_PASSWORD=$(openssl rand -hex 24)
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 32)
GRAFANA_ADMIN_PASSWORD=$(openssl rand -hex 16)
ENV
fi

# --wait: 컨테이너들의 상태 검사가 통과할 때까지 기다리고, 실패하면 0 이 아닌 값으로 끝난다.
docker compose --profile app up -d --build --wait --wait-timeout 600
curl -fsS http://localhost:8080/healthz
echo
