// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.controller.solutionrecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.jpa.properties.hibernate.generate_statistics=true",
    "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=off"
})
@AutoConfigureMockMvc
class SolutionRecordListQueryTest {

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
    @DisplayName("풀이 목록은 기록마다 문제를 따로 조회하지 않는다")
    void listDoesNotQueryProblemPerRecord() throws Exception {
        User author = createUser();
        for (int i = 0; i < 5; i++) {
            createSolutionRecord(author, createProblem());
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/api/me/solution-records")
                .with(authentication(new UsernamePasswordAuthenticationToken(author.getId(), null, List.of()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(5));

        // 사용자 확인 1 + 목록 1. 기록 5건의 문제를 따로 읽으면 7이 된다.
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(2);
    }

    @Test
    @DisplayName("정렬을 지정하지 않으면 최신 기록부터 반환한다")
    void listDefaultsToLatestFirst() throws Exception {
        User author = createUser();
        Problem problem = createProblem();
        SolutionRecord older = createSolutionRecord(author, problem);
        SolutionRecord newer = createSolutionRecord(author, problem);

        mockMvc.perform(get("/api/problems/{problemId}/public-solution-records", problem.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(newer.getId()))
            .andExpect(jsonPath("$.content[1].id").value(older.getId()));
    }

    @Test
    @DisplayName("공개 목록의 둘째 쪽부터는 번호를 먼저 찾아 그 쪽의 기록만 최신순으로 돌려준다")
    void publicListReadsOnlyRequestedPage() throws Exception {
        User author = createUser();
        // 공개 목록에는 다른 시험의 풀이도 섞이므로, 이 시험의 문제만 가진 플랫폼으로 거른다
        Problem problem = createProblem();
        List<SolutionRecord> records = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            records.add(createSolutionRecord(author, problem));
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        // 최신순으로 5, 4, 3, 2, 1 번째 기록이다. 두 건씩 나눈 둘째 쪽은 3, 2 번째 기록이다.
        mockMvc.perform(get("/api/public/solution-records")
                .param("platform", problem.getPlatform())
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.content[0].id").value(records.get(2).getId()))
            .andExpect(jsonPath("$.content[1].id").value(records.get(1).getId()))
            .andExpect(jsonPath("$.totalElements").value(5));

        // 번호 찾기 1 + 그 번호의 기록과 문제 1 + 총 건수 1
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
    }

    private User createUser() {
        return userRepository.save(User.builder()
            .email("list-" + UUID.randomUUID() + "@example.com")
            .password("encoded-password")
            .nickname("lister")
            .build());
    }

    private Problem createProblem() {
        return problemRepository.save(Problem.builder()
            .platform("LIST-" + UUID.randomUUID().toString().substring(0, 8))
            .problemNumber(UUID.randomUUID().toString())
            .title("목록 시험 문제")
            .difficulty("Bronze V")
            .build());
    }

    private SolutionRecord createSolutionRecord(User author, Problem problem) {
        return solutionRecordRepository.save(SolutionRecord.builder()
            .author(author)
            .problem(problem)
            .title("목록 시험 풀이")
            .solutionMemo("풀이 설명")
            .solvingStatus(SolvingStatus.SOLVED)
            .reviewNeeded(false)
            .visibility(Visibility.PUBLIC)
            .build());
    }
}
