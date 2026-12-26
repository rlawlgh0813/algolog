package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SolutionRecordRepository
    extends JpaRepository<SolutionRecord, Long>, JpaSpecificationExecutor<SolutionRecord> {

    // 목록 응답에 문제 정보가 들어가므로 문제를 같은 쿼리로 읽는다. 개수 쿼리에는 붙지 않는다.
    @Override
    @EntityGraph(attributePaths = "problem")
    Page<SolutionRecord> findAll(Specification<SolutionRecord> spec, Pageable pageable);

    // 총 건수를 세지 않고 한 쪽만 읽는다. 문제는 같은 쿼리로 읽는다. 총 건수를 따로 구할 때 쓴다.
    default List<SolutionRecord> findPageWithoutCount(Specification<SolutionRecord> spec, Pageable pageable) {
        return findBy(spec, query -> query.project("problem").slice(pageable)).getContent();
    }
}
