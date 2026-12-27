// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.controller.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.domain.solutionrecord.SolutionRecordChanged.Snapshot;
import com.algolog.domain.solutionrecord.SolvingStatus;
import com.algolog.global.config.KafkaConfig;
import com.algolog.repository.outbox.OutboxEventRepository;
import com.algolog.support.TestApi;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

// Kafka 를 거치는 길 전체(DB 에 쌓기 → 보내기 → 받아서 통계에 더하기)를 시험한다. 시험 안에서 브로커를 하나 띄운다.
@SpringBootTest(properties = "algolog.stats.mode=kafka")
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 3, bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class ProblemStatsKafkaTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    private TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(mockMvc, objectMapper);
    }

    @Test
    @DisplayName("풀이를 등록하면 Kafka 를 거쳐 문제 통계에 반영되고, 보낸 이벤트는 DB 에서 지워진다")
    void recordReachesStatsThroughKafka() throws Exception {
        String authorization = api.signupAndLogin("kafka");
        long problemId = api.createProblem(authorization);

        api.createRecord(authorization, problemId, SolvingStatus.SOLVED, true);

        await().atMost(TIMEOUT).untilAsserted(() -> {
            assertThat(api.stats(problemId).get("totalCount").asLong()).isEqualTo(1);
            assertThat(api.stats(problemId).get("reviewNeededCount").asLong()).isEqualTo(1);
            assertThat(outboxEventRepository.count()).isZero();
        });
        // 밀린 이벤트 수 지표가 등록되어 있다 (값을 세는 것은 OutboxRelayTest 에서 본다)
        assertThat(meterRegistry.find("algolog.outbox.pending").gauge()).isNotNull();
    }

    @Test
    @DisplayName("같은 메시지가 Kafka 에 두 번 들어와도 통계에는 한 번만 더한다")
    void duplicateMessageCountsOnce() throws Exception {
        long problemId = api.createProblem(api.signupAndLogin("duplicate"));
        String key = String.valueOf(problemId);
        String solved = payload(problemId, SolvingStatus.SOLVED);
        String needRetry = payload(problemId, SolvingStatus.NEED_RETRY);

        // 같은 키라 같은 파티션에 순서대로 쌓인다: 해결, 해결(중복), 다시 풀기
        kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, key, solved).get();
        kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, key, solved).get();
        kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, key, needRetry).get();

        // 마지막 메시지가 반영됐으면 앞의 둘은 이미 지나간 뒤다
        await().atMost(TIMEOUT).untilAsserted(() ->
            assertThat(api.stats(problemId).get("needRetryCount").asLong()).isEqualTo(1));
        assertThat(api.stats(problemId).get("solvedCount").asLong()).isEqualTo(1);
        assertThat(api.stats(problemId).get("totalCount").asLong()).isEqualTo(2);
    }

    @Test
    @DisplayName("읽을 수 없는 메시지가 섞여 와도 그것만 건너뛰고 나머지는 통계에 더한다")
    void unreadableMessageIsSkipped() throws Exception {
        long problemId = api.createProblem(api.signupAndLogin("unreadable"));
        String key = String.valueOf(problemId);

        kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, key, "not-json").get();
        kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, key, payload(problemId, SolvingStatus.SOLVED)).get();

        await().atMost(TIMEOUT).untilAsserted(() ->
            assertThat(api.stats(problemId).get("solvedCount").asLong()).isEqualTo(1));
    }

    private String payload(long problemId, SolvingStatus solvingStatus) {
        return objectMapper.writeValueAsString(new SolutionRecordChanged(
            UUID.randomUUID().toString(), 1L, problemId, null, new Snapshot(solvingStatus, false), Instant.now()));
    }
}
