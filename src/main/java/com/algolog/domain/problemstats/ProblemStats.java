// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.domain.problemstats;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 문제 하나의 풀이 통계. 행을 만들고 값을 더하는 일은 ProblemStatsRepository 의 쿼리가 DB 에서 바로 한다.
@Getter
@Entity
@Table(name = "problem_stats")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProblemStats {

    @Id
    private Long problemId;

    @Column(nullable = false)
    private long totalCount;

    @Column(nullable = false)
    private long solvedCount;

    @Column(nullable = false)
    private long needRetryCount;

    @Column(nullable = false)
    private long notSolvedCount;

    @Column(nullable = false)
    private long reviewNeededCount;
}
