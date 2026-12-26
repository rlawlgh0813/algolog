// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

public final class SolutionRecordSpecs {

    private SolutionRecordSpecs() {
    }

    /**
     * 값이 있는 조건만 SQL 에 넣는다.
     * "(:값 is null or 칸 = :값)" 으로 쓰면 값이 없어도 그 칸을 읽는 쿼리로 잡혀
     * 개수 쿼리가 색인만으로 끝나지 못하고 테이블 본문을 읽는다.
     */
    public static Specification<SolutionRecord> matching(
        Long authorId,
        Visibility visibility,
        Long problemId,
        String platform,
        String difficulty,
        SolvingStatus solvingStatus,
        Boolean reviewNeeded
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (authorId != null) {
                predicates.add(cb.equal(root.get("author").get("id"), authorId));
            }
            if (visibility != null) {
                predicates.add(cb.equal(root.get("visibility"), visibility));
            }
            if (problemId != null) {
                predicates.add(cb.equal(root.get("problem").get("id"), problemId));
            }
            if (platform != null) {
                predicates.add(cb.equal(root.get("problem").get("platform"), platform));
            }
            if (difficulty != null) {
                predicates.add(cb.equal(root.get("problem").get("difficulty"), difficulty));
            }
            if (solvingStatus != null) {
                predicates.add(cb.equal(root.get("solvingStatus"), solvingStatus));
            }
            if (reviewNeeded != null) {
                predicates.add(cb.equal(root.get("reviewNeeded"), reviewNeeded));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
