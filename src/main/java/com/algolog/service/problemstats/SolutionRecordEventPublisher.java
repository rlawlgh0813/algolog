// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.problemstats;

import com.algolog.domain.outbox.OutboxEvent;
import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.repository.outbox.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

// 풀이가 바뀐 사실을 알린다. 풀이를 저장하는 트랜잭션 안에서 불린다.
@Component
public class SolutionRecordEventPublisher {

    private final boolean viaKafka;
    private final OutboxEventRepository outboxEventRepository;
    private final ProblemStatsService problemStatsService;
    private final ObjectMapper objectMapper;

    public SolutionRecordEventPublisher(
        @Value("${algolog.stats.mode}") String mode,
        OutboxEventRepository outboxEventRepository,
        ProblemStatsService problemStatsService,
        ObjectMapper objectMapper
    ) {
        this.viaKafka = "kafka".equals(mode);
        this.outboxEventRepository = outboxEventRepository;
        this.problemStatsService = problemStatsService;
        this.objectMapper = objectMapper;
    }

    public void publish(SolutionRecordChanged event) {
        if (viaKafka) {
            // 여기서 Kafka 로 바로 보내지 않는다. 풀이와 같은 트랜잭션으로 DB 에 적어 두면
            // 풀이만 저장되고 이벤트는 사라지는 일이 없고, Kafka 가 멈춰 있어도 등록은 된다. 보내는 일은 OutboxRelay 가 한다.
            // 같은 문제의 이벤트가 같은 파티션으로 가도록 문제 번호를 키로 쓴다.
            outboxEventRepository.save(
                new OutboxEvent(String.valueOf(event.problemId()), objectMapper.writeValueAsString(event)));
        } else {
            // Kafka 없이 도는 로컬 · 시험용. 같은 트랜잭션에서 바로 통계에 더한다.
            problemStatsService.apply(event);
        }
    }
}
