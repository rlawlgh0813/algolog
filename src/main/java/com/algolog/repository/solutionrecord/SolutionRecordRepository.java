package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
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
}
