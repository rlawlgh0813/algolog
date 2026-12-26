// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.problemstats;

import com.algolog.domain.solutionrecord.SolutionRecordChanged;
import com.algolog.global.config.KafkaConfig;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

// Kafka 에서 풀이 변경 이벤트를 받아 문제 통계에 반영한다.
@Slf4j
@Component
@ConditionalOnProperty(name = "algolog.stats.mode", havingValue = "kafka")
@RequiredArgsConstructor
public class ProblemStatsConsumer {

    private final ProblemStatsService problemStatsService;
    private final ObjectMapper objectMapper;

    // 한 번에 받은 메시지 묶음(최대 500건)을 한 트랜잭션으로 반영한다. 한 건마다 커밋하면 등록이 몰릴 때 통계가 따라가지 못한다.
    // 처리가 끝난 뒤에 "여기까지 읽었다"고 Kafka 에 알린다. 그 전에 죽으면 같은 묶음을 다시 받는다.
    // DB 오류가 나면 기본 설정대로 묶음 전체를 9번 더 시도한 뒤 오류 로그를 남기고 다음 묶음으로 넘어간다.
    @KafkaListener(topics = KafkaConfig.SOLUTION_RECORD_TOPIC, batch = "true")
    public void onMessages(List<String> payloads) {
        List<SolutionRecordChanged> events = new ArrayList<>();
        for (String payload : payloads) {
            try {
                events.add(objectMapper.readValue(payload, SolutionRecordChanged.class));
            } catch (JacksonException exception) {
                // 읽을 수 없는 메시지는 다시 받아도 읽을 수 없다. 묶음 전체가 버려지지 않게 이것만 남기고 넘어간다.
                log.error("읽을 수 없는 이벤트를 건너뜀: {}", payload, exception);
            }
        }
        int skipped = problemStatsService.applyAllOnce(events);
        if (skipped > 0) {
            log.info("이미 반영한 이벤트 {}건을 건너뜀", skipped);
        }
    }
}
