// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.controller.solutionrecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algolog.domain.problem.Problem;
import com.algolog.domain.solutionrecord.SolutionRecord;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import com.algolog.domain.user.User;
import com.algolog.repository.problem.ProblemRepository;
import com.algolog.repository.solutionrecord.SolutionRecordRepository;
import com.algolog.repository.user.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

// 시험에서는 Redis 대신 메모리 캐시를 쓴다. 캐시가 걸리는 자리와 키는 같다.
@SpringBootTest(properties = {
    "spring.cache.type=simple",
    "spring.jpa.properties.hibernate.generate_statistics=true",
    "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=off"
})
@AutoConfigureMockMvc
class PublicRecordCountCacheTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolutionRecordRepository solutionRecordRepository;

    @Test
    @DisplayName("공개 풀이 목록의 총 건수는 두 번째 요청부터 다시 세지 않는다")
    void secondRequestSkipsCountQuery() throws Exception {
        String platform = createPublicRecords(3);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        mockMvc.perform(get("/api/public/solution-records").param("platform", platform).param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.totalElements").value(3));
        // 목록 1 + 개수 1
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);

        statistics.clear();
        mockMvc.perform(get("/api/public/solution-records").param("platform", platform).param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.totalElements").value(3));
        // 목록 1. 개수는 캐시에서 읽는다.
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("검색 조건이 다르면 총 건수를 따로 기억한다")
    void differentFiltersKeepSeparateCounts() throws Exception {
        String platformWithThree = createPublicRecords(3);
        String platformWithFive = createPublicRecords(5);

        for (int round = 0; round < 2; round++) {
            mockMvc.perform(get("/api/public/solution-records").param("platform", platformWithThree).param("size", "2"))
                .andExpect(jsonPath("$.totalElements").value(3));
            mockMvc.perform(get("/api/public/solution-records").param("platform", platformWithFive).param("size", "2"))
                .andExpect(jsonPath("$.totalElements").value(5));
        }
    }

    // 같은 플랫폼 이름으로 공개 풀이를 count 건 만들고 그 플랫폼 이름을 돌려준다.
    private String createPublicRecords(int count) {
        String platform = "CACHE-" + UUID.randomUUID().toString().substring(0, 8);
        User author = userRepository.save(User.builder()
            .email("cache-" + UUID.randomUUID() + "@example.com")
            .password("encoded-password")
            .nickname("cacher")
            .build());
        for (int i = 0; i < count; i++) {
            Problem problem = problemRepository.save(Problem.builder()
                .platform(platform)
                .problemNumber(UUID.randomUUID().toString())
                .title("캐시 시험 문제")
                .difficulty("Bronze V")
                .build());
            solutionRecordRepository.save(SolutionRecord.builder()
                .author(author)
                .problem(problem)
                .title("캐시 시험 풀이")
                .solutionMemo("풀이 설명")
                .solvingStatus(SolvingStatus.SOLVED)
                .reviewNeeded(false)
                .visibility(Visibility.PUBLIC)
                .build());
        }
        return platform;
    }
}
