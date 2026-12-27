package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SolutionRecordRepository
    extends JpaRepository<SolutionRecord, Long>, JpaSpecificationExecutor<SolutionRecord>, SolutionRecordIdQuery {

    // 목록 응답에 문제 정보가 들어가므로 문제를 같은 쿼리로 읽는다. 개수 쿼리에는 붙지 않는다.
    @Override
    @EntityGraph(attributePaths = "problem")
    Page<SolutionRecord> findAll(Specification<SolutionRecord> spec, Pageable pageable);

    @EntityGraph(attributePaths = "problem")
    List<SolutionRecord> findWithProblemByIdIn(Collection<Long> ids);

    // 총 건수를 세지 않고 한 쪽만 읽는다. 총 건수를 따로 구할 때 쓴다.
    default List<SolutionRecord> findPageWithoutCount(Specification<SolutionRecord> spec, Pageable pageable) {
        // 첫 쪽은 건너뛸 줄이 없으니 한 쿼리로 읽는다. 첫 쪽까지 두 번으로 나누면 처리량이 13% 줄었다 (docs/performance.md).
        if (pageable.getOffset() == 0) {
            return findBy(spec, query -> query.project("problem").slice(pageable)).getContent();
        }
        // 둘째 쪽부터는 그 쪽에 들어갈 번호만 먼저 찾고(색인만 읽는다), 그 번호의 본문과 문제를 읽는다.
        // 한 쿼리로 읽으면 건너뛰는 줄마다 본문과 문제까지 읽고 버려서, 뒤쪽으로 갈수록 느려진다 (docs/incident-report.md).
        // 색인을 읽는 양은 여전히 쪽 번호에 비례한다. 공개 풀이가 수백만 건이 되면 쪽 번호 대신
        // 마지막으로 본 기록을 기준으로 다음 쪽을 읽는 방식으로 바꾼다.
        List<Long> ids = findIds(spec, pageable);
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, SolutionRecord> byId = findWithProblemByIdIn(ids).stream()
            .collect(Collectors.toMap(SolutionRecord::getId, Function.identity()));
        // 번호를 찾은 순서(정렬된 순서)대로 놓는다. 그 사이에 지워진 기록은 뺀다.
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }
}
