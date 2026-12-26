-- Author: Jiho Kim <rlawlgh0813@gmail.com>
-- 문제별 풀이 통계. 풀이가 등록 · 수정 · 삭제될 때마다 더하고 뺀다.
CREATE TABLE problem_stats (
    problem_id BIGINT NOT NULL,
    total_count BIGINT NOT NULL,
    solved_count BIGINT NOT NULL,
    need_retry_count BIGINT NOT NULL,
    not_solved_count BIGINT NOT NULL,
    review_needed_count BIGINT NOT NULL,
    PRIMARY KEY (problem_id),
    CONSTRAINT fk_problem_stats_problem FOREIGN KEY (problem_id) REFERENCES problems (id)
);

-- 이미 있는 풀이로 통계를 채운다.
INSERT INTO problem_stats
    (problem_id, total_count, solved_count, need_retry_count, not_solved_count, review_needed_count)
SELECT problem_id,
       COUNT(*),
       SUM(CASE WHEN solving_status = 'SOLVED' THEN 1 ELSE 0 END),
       SUM(CASE WHEN solving_status = 'NEED_RETRY' THEN 1 ELSE 0 END),
       SUM(CASE WHEN solving_status = 'NOT_SOLVED' THEN 1 ELSE 0 END),
       SUM(CASE WHEN review_needed THEN 1 ELSE 0 END)
FROM solution_records
GROUP BY problem_id;

-- 통계에 이미 반영한 이벤트. 같은 이벤트가 다시 와도 한 번만 센다.
-- 지우는 작업은 아직 없다. 행이 많아지면 Kafka 보관 기간보다 오래된 것을 주기적으로 지운다.
CREATE TABLE processed_events (
    event_id VARCHAR(36) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (event_id)
);

-- Kafka 로 보낼 이벤트. 풀이를 저장하는 트랜잭션 안에서 함께 넣고, 보낸 뒤 지운다.
CREATE TABLE outbox_events (
    id BIGINT NOT NULL AUTO_INCREMENT,
    message_key VARCHAR(50) NOT NULL,
    payload VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
);
