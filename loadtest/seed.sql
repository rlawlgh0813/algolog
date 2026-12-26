-- Author: Jiho Kim <rlawlgh0813@gmail.com>
-- 부하 시험용 데이터: 사용자 1,000명 · 문제 2,000개 · 풀이 기록 100,000건
-- 먼저 loadtest@loadtest.example 계정을 API 로 가입시킨 뒤 실행한다 (seed.sh 가 해 준다).
-- 그 계정에 풀이 5,000건을 몰아 "내 풀이 목록" 을 시험한다.
SET SESSION cte_max_recursion_depth = 200000;

INSERT INTO users (email, password, nickname, created_at, updated_at)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 1000)
SELECT CONCAT('seed', n, '@loadtest.example'), 'seeded-account-without-login', CONCAT('seed', n), NOW(6), NOW(6)
FROM seq;

INSERT INTO problems (platform, problem_number, title, difficulty, created_at, updated_at)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 2000)
SELECT ELT(1 + n % 3, 'BOJ', 'PROGRAMMERS', 'LEETCODE'),
       CONCAT('L', n),
       CONCAT('부하 시험 문제 ', n),
       ELT(1 + n % 5, 'Bronze', 'Silver', 'Gold', 'Platinum', 'Level 2'),
       NOW(6), NOW(6)
FROM seq;

-- 값끼리 서로 엮이지 않도록 항목마다 다른 소금으로 CRC32 를 돌린다.
-- 공개 70% · 해결 60% / 재시도 20% / 미해결 20% · 복습 필요 30% · 작성 시각은 최근 1년에 고르게.
INSERT INTO solution_records
    (author_id, problem_id, title, solution_memo, mistake_note, solving_status, review_needed, visibility, created_at, updated_at)
WITH RECURSIVE seq (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 100000)
SELECT CASE WHEN n <= 5000 THEN heavy.id ELSE u.id END,
       p.id,
       CONCAT('풀이 기록 ', n),
       CONCAT('접근 방법 ', n, ': ', REPEAT('입력 범위를 보고 정렬 뒤 두 포인터로 풀었다. ', 20)),
       CASE WHEN CRC32(CONCAT('m', n)) % 2 = 0 THEN NULL
            ELSE REPEAT('경계값을 놓쳐 한 번 틀렸다. ', 8) END,
       ELT(1 + CASE WHEN CRC32(CONCAT('s', n)) % 10 < 6 THEN 0
                    WHEN CRC32(CONCAT('s', n)) % 10 < 8 THEN 1 ELSE 2 END,
           'SOLVED', 'NEED_RETRY', 'NOT_SOLVED'),
       CRC32(CONCAT('r', n)) % 10 < 3,
       CASE WHEN CRC32(CONCAT('v', n)) % 10 < 7 THEN 'PUBLIC' ELSE 'PRIVATE' END,
       NOW(6) - INTERVAL (n * 315) SECOND,
       NOW(6) - INTERVAL (n * 315) SECOND
FROM seq
JOIN users heavy ON heavy.email = 'loadtest@loadtest.example'
JOIN users u ON u.email = CONCAT('seed', 1 + CRC32(CONCAT('a', n)) % 1000, '@loadtest.example')
JOIN problems p ON p.problem_number = CONCAT('L', 1 + CRC32(CONCAT('p', n)) % 2000)
               AND p.platform = ELT(1 + (1 + CRC32(CONCAT('p', n)) % 2000) % 3, 'BOJ', 'PROGRAMMERS', 'LEETCODE');

-- 풀이를 SQL 로 바로 넣어 이벤트가 나가지 않았으므로, 문제별 통계를 여기서 채운다.
INSERT INTO problem_stats
    (problem_id, total_count, solved_count, need_retry_count, not_solved_count, review_needed_count)
SELECT problem_id,
       COUNT(*),
       SUM(solving_status = 'SOLVED'),
       SUM(solving_status = 'NEED_RETRY'),
       SUM(solving_status = 'NOT_SOLVED'),
       SUM(review_needed)
FROM solution_records
GROUP BY problem_id;

SELECT 'users' AS tbl, COUNT(*) AS cnt, MIN(id) AS min_id, MAX(id) AS max_id FROM users
UNION ALL SELECT 'problems', COUNT(*), MIN(id), MAX(id) FROM problems
UNION ALL SELECT 'solution_records', COUNT(*), MIN(id), MAX(id) FROM solution_records;
