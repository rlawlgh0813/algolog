#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 요청 한 건이 MySQL 에 보내는 SQL 을 general_log 로 받아 적는다.
# 사용: loadtest/sql-per-request.sh '/api/public/solution-records?page=0&size=20&sort=createdAt,desc'
set -euo pipefail
PATH_AND_QUERY="${1:?주소가 필요합니다}"
BASE_URL="${BASE_URL:-http://localhost:8080}"
root() { docker exec -i algolog-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N 2>/dev/null' ; }

echo "SET GLOBAL log_output='TABLE'; TRUNCATE mysql.general_log; SET GLOBAL general_log='ON';" | root
curl -fsS -o /dev/null "$BASE_URL$PATH_AND_QUERY"
echo "SET GLOBAL general_log='OFF';
SELECT CONVERT(argument USING utf8mb4) FROM mysql.general_log
WHERE command_type IN ('Query', 'Execute') AND CONVERT(argument USING utf8mb4) LIKE 'select%' AND CONVERT(argument USING utf8mb4) NOT LIKE '%general_log%'
ORDER BY event_time;" | root
