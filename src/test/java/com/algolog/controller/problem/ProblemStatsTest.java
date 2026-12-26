// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.controller.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.domain.solutionrecord.SolutionRecordChanged.Snapshot;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.domain.solutionrecord.Visibility;
import com.algolog.dto.solutionrecord.SolutionRecordUpdateRequest;
import com.algolog.service.problemstats.ProblemStatsService;
import com.algolog.support.ConcurrentRequests;
import com.algolog.support.TestApi;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// 기본 설정(algolog.stats.mode=sync)에서는 풀이를 저장하는 트랜잭션 안에서 통계에 바로 더한다.
@SpringBootTest
@AutoConfigureMockMvc
class ProblemStatsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProblemStatsService problemStatsService;

    private TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(mockMvc, objectMapper);
    }

    @Test
    @DisplayName("풀이를 등록 · 수정 · 삭제하면 문제 통계가 따라 바뀐다")
    void statsFollowRecordChanges() throws Exception {
        String authorization = api.signupAndLogin("stats");
        long problemId = api.createProblem(authorization);
        assertStats(problemId, 0, 0, 0, 0, 0);

        long recordId = api.createRecord(authorization, problemId, SolvingStatus.SOLVED, false);
        api.createRecord(authorization, problemId, SolvingStatus.NOT_SOLVED, true);
        assertStats(problemId, 2, 1, 0, 1, 1);

        // 첫 풀이를 "다시 풀기 · 복습 필요"로 고친다
        SolutionRecordUpdateRequest update = new SolutionRecordUpdateRequest(
            "고친 풀이", "풀이 설명", null, SolvingStatus.NEED_RETRY, true, Visibility.PRIVATE);
        mockMvc.perform(patch("/api/solution-records/{solutionRecordId}", recordId)
                .header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(update)))
            .andExpect(status().isOk());
        assertStats(problemId, 2, 0, 1, 1, 2);

        mockMvc.perform(delete("/api/solution-records/{solutionRecordId}", recordId)
                .header("Authorization", authorization))
            .andExpect(status().isNoContent());
        assertStats(problemId, 1, 0, 0, 1, 1);
    }

    @Test
    @DisplayName("없는 문제의 통계를 요청하면 404 응답을 반환한다")
    void statsOfMissingProblem() throws Exception {
        mockMvc.perform(get("/api/problems/{problemId}/stats", 999_999_999L))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("PROBLEM_NOT_FOUND"));
    }

    @Test
    @DisplayName("같은 이벤트를 두 번 받아도 통계에는 한 번만 더한다")
    void sameEventCountsOnce() throws Exception {
        long problemId = api.createProblem(api.signupAndLogin("twice"));
        SolutionRecordChanged event = solvedRecordCreated(problemId);

        assertThat(problemStatsService.applyOnce(event)).isTrue();
        assertThat(problemStatsService.applyOnce(event)).isFalse();

        assertStats(problemId, 1, 1, 0, 0, 0);
    }

    @Test
    @DisplayName("같은 이벤트가 동시에 열 번 와도 통계에는 한 번만 더한다")
    void sameEventArrivingTogetherCountsOnce() throws Exception {
        long problemId = api.createProblem(api.signupAndLogin("together"));
        SolutionRecordChanged event = solvedRecordCreated(problemId);

        List<Integer> applied = ConcurrentRequests.statuses(10, () -> problemStatsService.applyOnce(event) ? 1 : 0);

        assertThat(applied.stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
        assertStats(problemId, 1, 1, 0, 0, 0);
    }

    private SolutionRecordChanged solvedRecordCreated(long problemId) {
        return new SolutionRecordChanged(
            UUID.randomUUID().toString(), 1L, problemId, null, new Snapshot(SolvingStatus.SOLVED, false), Instant.now());
    }

    private void assertStats(long problemId, long total, long solved, long needRetry, long notSolved, long reviewNeeded)
        throws Exception {
        JsonNode stats = api.stats(problemId);
        assertThat(List.of(
            stats.get("totalCount").asLong(),
            stats.get("solvedCount").asLong(),
            stats.get("needRetryCount").asLong(),
            stats.get("notSolvedCount").asLong(),
            stats.get("reviewNeededCount").asLong()
        )).as("전체 · 해결 · 다시 풀기 · 미해결 · 복습 필요").containsExactly(total, solved, needRetry, notSolved, reviewNeeded);
    }
}
