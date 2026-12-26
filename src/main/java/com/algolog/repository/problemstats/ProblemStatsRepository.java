// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.repository.problemstats;

import com.algolog.domain.problemstats.ProblemStats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProblemStatsRepository extends JpaRepository<ProblemStats, Long> {

    // 이벤트를 반영했다는 표시를 남긴다. 처음 보는 이벤트면 1, 이미 표시가 있으면 0 을 돌려준다.
    // event_id 가 기본 키라서 같은 이벤트가 동시에 와도 표시는 하나만 들어간다.
    @Modifying
    @Query(value = """
        INSERT IGNORE INTO processed_events (event_id, processed_at)
        VALUES (:eventId, CURRENT_TIMESTAMP(6))
        """, nativeQuery = true)
    int markProcessed(@Param("eventId") String eventId);

    @Modifying
    @Query(value = """
        INSERT IGNORE INTO problem_stats
            (problem_id, total_count, solved_count, need_retry_count, not_solved_count, review_needed_count)
        VALUES (:problemId, 0, 0, 0, 0, 0)
        """, nativeQuery = true)
    int createIfAbsent(@Param("problemId") Long problemId);

    // 값을 읽어 와서 고쳐 쓰지 않고 DB 에서 바로 더한다. 여러 건이 동시에 와도 더한 값을 잃지 않는다.
    @Modifying
    @Query("""
        update ProblemStats s
        set s.totalCount = s.totalCount + :total,
            s.solvedCount = s.solvedCount + :solved,
            s.needRetryCount = s.needRetryCount + :needRetry,
            s.notSolvedCount = s.notSolvedCount + :notSolved,
            s.reviewNeededCount = s.reviewNeededCount + :reviewNeeded
        where s.problemId = :problemId
        """)
    int add(
        @Param("problemId") Long problemId,
        @Param("total") int total,
        @Param("solved") int solved,
        @Param("needRetry") int needRetry,
        @Param("notSolved") int notSolved,
        @Param("reviewNeeded") int reviewNeeded
    );
}
