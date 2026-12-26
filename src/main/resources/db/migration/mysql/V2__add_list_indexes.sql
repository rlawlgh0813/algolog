-- Author: Jiho Kim <rlawlgh0813@gmail.com>
-- 목록 조회용 색인. 10만 건에서 잰 결과는 docs/performance.md 에 있다.
--
-- 최신순 20건: 조건 칸 뒤에 created_at 을 붙여 정렬 없이 색인 순서대로 읽는다.
CREATE INDEX idx_solution_records_visibility_created ON solution_records (visibility, created_at);
CREATE INDEX idx_solution_records_author_created ON solution_records (author_id, created_at);

-- 개수 세기: 거르는 칸과 조인 칸을 색인에 담아 테이블 본문을 읽지 않게 한다.
-- 문제 조건이 있으면 problem_id 로 시작하는 색인을, 없으면 visibility 로 시작하는 색인을 탄다.
CREATE INDEX idx_solution_records_problem_filter
    ON solution_records (problem_id, visibility, created_at, solving_status, review_needed);
CREATE INDEX idx_solution_records_visibility_filter
    ON solution_records (visibility, solving_status, review_needed, problem_id);

-- 앞 칸이 새 색인과 겹치는 예전 색인은 지운다.
DROP INDEX idx_solution_records_visibility ON solution_records;
DROP INDEX idx_solution_records_author ON solution_records;
DROP INDEX idx_solution_records_problem ON solution_records;
