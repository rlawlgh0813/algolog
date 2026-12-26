#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 부하 시험 계정을 API 로 가입시키고 seed.sql 을 넣는다. 빈 DB 에서 한 번만 실행한다.
set -euo pipefail
cd "$(dirname "$0")"
BASE_URL="${BASE_URL:-http://localhost:8080}"

curl -fsS -o /dev/null -X POST "$BASE_URL/api/auth/signup" \
  -H 'Content-Type: application/json' \
  -d '{"email":"loadtest@loadtest.example","password":"password1234","nickname":"loadtest"}'

time docker exec -i algolog-mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < seed.sql
