// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;

// Spring Data 가 이름(인터페이스 이름 + Impl)으로 찾아 SolutionRecordRepository 에 붙인다.
class SolutionRecordIdQueryImpl implements SolutionRecordIdQuery {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Long> findIds(Specification<SolutionRecord> spec, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<SolutionRecord> root = query.from(SolutionRecord.class);
        query.select(root.get("id"))
            .where(spec.toPredicate(root, query, cb))
            .orderBy(QueryUtils.toOrders(pageable.getSort(), root, cb));
        return entityManager.createQuery(query)
            .setFirstResult(Math.toIntExact(pageable.getOffset()))
            .setMaxResults(pageable.getPageSize())
            .getResultList();
    }
}
