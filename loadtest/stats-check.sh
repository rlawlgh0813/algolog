#!/usr/bin/env bash
# Author: Jiho Kim <rlawlgh0813@gmail.com>
# 문제 통계(problem_stats)가 풀이를 처음부터 다시 센 값과 같은지 확인한다. mismatched 가 0 이면 같다.
# 아직 보내지 않은 이벤트(outbox)가 남아 있으면 통계가 따라오는 중이므로 0 이 될 때까지 기다렸다가 본다.
set -euo pipefail
docker exec -i algolog-mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" 2>/dev/null' <<'SQL'
SELECT (SELECT COUNT(*) FROM outbox_events) AS outbox_left,
       (SELECT COUNT(*) FROM solution_records) AS records,
       (SELECT COALESCE(SUM(total_count), 0) FROM problem_stats) AS stats_total,
       (SELECT COUNT(*)
        FROM problems p
        LEFT JOIN (SELECT problem_id,
                          COUNT(*) AS total,
                          SUM(solving_status = 'SOLVED') AS solved,
                          SUM(solving_status = 'NEED_RETRY') AS need_retry,
                          SUM(solving_status = 'NOT_SOLVED') AS not_solved,
                          SUM(review_needed) AS review_needed
                   FROM solution_records
                   GROUP BY problem_id) r ON r.problem_id = p.id
        LEFT JOIN problem_stats s ON s.problem_id = p.id
        WHERE COALESCE(s.total_count, 0) <> COALESCE(r.total, 0)
           OR COALESCE(s.solved_count, 0) <> COALESCE(r.solved, 0)
           OR COALESCE(s.need_retry_count, 0) <> COALESCE(r.need_retry, 0)
           OR COALESCE(s.not_solved_count, 0) <> COALESCE(r.not_solved, 0)
           OR COALESCE(s.review_needed_count, 0) <> COALESCE(r.review_needed, 0)) AS mismatched;
SQL
