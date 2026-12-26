// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.domain.solutionrecord;

import java.time.Instant;
import java.util.UUID;

// 풀이 하나가 바뀐 사실. before 가 없으면 등록, after 가 없으면 삭제, 둘 다 있으면 수정이다.
public record SolutionRecordChanged(
    String eventId,
    Long solutionRecordId,
    Long problemId,
    Snapshot before,
    Snapshot after,
    Instant occurredAt
) {

    // 통계에 쓰이는 값만 담는다.
    public record Snapshot(SolvingStatus solvingStatus, boolean reviewNeeded) {

        public static Snapshot of(SolutionRecord solutionRecord) {
            return new Snapshot(solutionRecord.getSolvingStatus(), solutionRecord.isReviewNeeded());
        }
    }

    public static SolutionRecordChanged of(SolutionRecord solutionRecord, Snapshot before, Snapshot after) {
        return new SolutionRecordChanged(
            UUID.randomUUID().toString(),
            solutionRecord.getId(),
            solutionRecord.getProblem().getId(),
            before,
            after,
            Instant.now()
        );
    }
}
