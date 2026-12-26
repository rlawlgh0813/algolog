// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.dto.problem;

import com.algolog.domain.problemstats.ProblemStats;

public record ProblemStatsResponse(
    Long problemId,
    long totalCount,
    long solvedCount,
    long needRetryCount,
    long notSolvedCount,
    long reviewNeededCount
) {

    public static ProblemStatsResponse from(ProblemStats stats) {
        return new ProblemStatsResponse(
            stats.getProblemId(),
            stats.getTotalCount(),
            stats.getSolvedCount(),
            stats.getNeedRetryCount(),
            stats.getNotSolvedCount(),
            stats.getReviewNeededCount()
        );
    }

    // 아직 풀이가 하나도 없는 문제
    public static ProblemStatsResponse empty(Long problemId) {
        return new ProblemStatsResponse(problemId, 0, 0, 0, 0, 0);
    }
}
