// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.repository.solutionrecord;

import com.algolog.domain.solutionrecord.SolutionRecord;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

public interface SolutionRecordIdQuery {

    // 조건과 정렬에 맞는 풀이 한 쪽의 번호만 읽는다. 조건 칸과 정렬 칸이 색인에 있으면 본문을 읽지 않는다.
    List<Long> findIds(Specification<SolutionRecord> spec, Pageable pageable);
}
