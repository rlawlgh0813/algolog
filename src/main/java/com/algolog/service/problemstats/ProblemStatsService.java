// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.problemstats;

import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.domain.solutionrecord.SolutionRecordChanged.Snapshot;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.dto.problem.ProblemStatsResponse;
import com.algolog.global.exception.BusinessException;
import com.algolog.global.exception.ErrorCode;
import com.algolog.repository.problem.ProblemRepository;
import com.algolog.repository.problemstats.ProblemStatsRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProblemStatsService {

    private final ProblemStatsRepository problemStatsRepository;
    private final ProblemRepository problemRepository;

    @Transactional(readOnly = true)
    public ProblemStatsResponse get(Long problemId) {
        return problemStatsRepository.findById(problemId)
            .map(ProblemStatsResponse::from)
            .orElseGet(() -> {
                if (!problemRepository.existsById(problemId)) {
                    throw new BusinessException(ErrorCode.PROBLEM_NOT_FOUND);
                }
                return ProblemStatsResponse.empty(problemId);
            });
    }

    /**
     * 처음 보는 이벤트일 때만 통계에 반영한다. 반영했으면 true, 이미 반영한 이벤트라 건너뛰었으면 false.
     * "반영했다"는 표시와 통계 더하기가 한 트랜잭션이라, 둘 중 하나만 남는 일은 없다.
     */
    @Transactional
    public boolean applyOnce(SolutionRecordChanged event) {
        if (problemStatsRepository.markProcessed(event.eventId()) == 0) {
            return false;
        }
        apply(event);
        return true;
    }

    /** 여러 이벤트를 한 트랜잭션으로 반영한다. 이미 반영해서 건너뛴 건수를 돌려준다. */
    @Transactional
    public int applyAllOnce(List<SolutionRecordChanged> events) {
        int skipped = 0;
        for (SolutionRecordChanged event : events) {
            if (!applyOnce(event)) {
                skipped++;
            }
        }
        return skipped;
    }

    @Transactional
    public void apply(SolutionRecordChanged event) {
        if (add(event) == 0) {
            // 이 문제의 첫 풀이라 통계 행이 아직 없다. 만들고 다시 더한다.
            problemStatsRepository.createIfAbsent(event.problemId());
            add(event);
        }
    }

    // 바뀐 뒤 값에서 바뀌기 전 값을 뺀 만큼 더한다. 등록은 +1, 삭제는 -1, 수정은 옮겨 간 칸만 바뀐다.
    private int add(SolutionRecordChanged event) {
        Snapshot before = event.before();
        Snapshot after = event.after();
        return problemStatsRepository.add(
            event.problemId(),
            one(after != null) - one(before != null),
            one(has(after, SolvingStatus.SOLVED)) - one(has(before, SolvingStatus.SOLVED)),
            one(has(after, SolvingStatus.NEED_RETRY)) - one(has(before, SolvingStatus.NEED_RETRY)),
            one(has(after, SolvingStatus.NOT_SOLVED)) - one(has(before, SolvingStatus.NOT_SOLVED)),
            one(after != null && after.reviewNeeded()) - one(before != null && before.reviewNeeded())
        );
    }

    private static boolean has(Snapshot snapshot, SolvingStatus status) {
        return snapshot != null && snapshot.solvingStatus() == status;
    }

    private static int one(boolean condition) {
        return condition ? 1 : 0;
    }
}
