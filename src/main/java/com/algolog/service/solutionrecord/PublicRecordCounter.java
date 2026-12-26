// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.solutionrecord;

import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import com.algolog.repository.solutionrecord.SolutionRecordRepository;
import com.algolog.repository.solutionrecord.SolutionRecordSpecs;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PublicRecordCounter {

    private final SolutionRecordRepository solutionRecordRepository;

    // 공개 풀이 총 건수는 요청마다 공개 풀이 전체를 세는 쿼리라서, 검색 조건 조합별로 잠시 기억한다.
    // 기억하는 시간(spring.cache.redis.time-to-live) 동안 총 건수는 실제보다 늦을 수 있다.
    // 기억한 값이 지워진 순간에는 동시에 들어온 요청들이 각자 다시 센다. 잰 영향이 작아 잠금은 두지 않았다
    // (docs/performance.md 의 "값이 지워지는 순간").
    @Cacheable("publicRecordCount")
    public long count(String platform, String difficulty, SolvingStatus solvingStatus, Boolean reviewNeeded) {
        return solutionRecordRepository.count(SolutionRecordSpecs.matching(
            null, Visibility.PUBLIC, null, platform, difficulty, solvingStatus, reviewNeeded));
    }
}
