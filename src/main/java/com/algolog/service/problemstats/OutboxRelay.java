// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.problemstats;

import com.algolog.domain.outbox.OutboxEvent;
import com.algolog.global.config.KafkaConfig;
import com.algolog.repository.outbox.OutboxEventRepository;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// DB 에 쌓인 이벤트를 Kafka 로 보내고, 보낸 것을 지운다.
@Slf4j
@Component
@ConditionalOnProperty(name = "algolog.stats.mode", havingValue = "kafka")
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MeterRegistry meterRegistry;

    // 아직 Kafka 로 보내지 못한 이벤트 수 (지표 algolog_outbox_pending). 이 값이 계속 크면 통계가 밀리고 있다.
    private final AtomicLong pending = new AtomicLong();

    @PostConstruct
    void registerPendingGauge() {
        meterRegistry.gauge("algolog.outbox.pending", pending);
    }

    // 지표를 읽을 때마다 세지 않고 미리 세어 둔다. DB 가 막혔을 때 지표 읽기까지 같이 막히지 않게 하려는 것이다.
    @Scheduled(fixedDelayString = "${algolog.outbox.count-interval-ms:5000}")
    public void countPending() {
        pending.set(outboxEventRepository.count());
    }

    // 한 번에 읽는 건수. findTop100ByOrderByIdAsc 의 100 과 같아야 한다.
    private static final int BATCH_SIZE = 100;

    // 앱이 한 대라는 전제다. 여러 대로 늘리면 같은 이벤트를 서로 보내므로,
    // 읽을 때 행을 잠가 나눠 갖거나(SELECT ... FOR UPDATE SKIP LOCKED) DB 변경 기록을 읽는 방식(CDC)으로 바꾼다.
    @Scheduled(fixedDelayString = "${algolog.outbox.poll-interval-ms:200}")
    public void relay() {
        // 꽉 찬 묶음을 모두 보냈으면 더 남아 있을 수 있으니 쉬지 않고 이어서 보낸다. 못 보낸 것이 있으면 다음 차례로 미룬다.
        while (relayBatch() == BATCH_SIZE) {
        }
    }

    private int relayBatch() {
        List<OutboxEvent> batch = outboxEventRepository.findTop100ByOrderByIdAsc();
        if (batch.isEmpty()) {
            return 0;
        }

        // 한꺼번에 보내 놓고 답을 기다린다. 하나씩 보내고 기다리는 것보다 빠르다.
        List<CompletableFuture<?>> sends = new ArrayList<>();
        try {
            for (OutboxEvent event : batch) {
                sends.add(kafkaTemplate.send(KafkaConfig.SOLUTION_RECORD_TOPIC, event.getMessageKey(), event.getPayload()));
            }
            for (CompletableFuture<?> send : sends) {
                send.get(5, TimeUnit.SECONDS);
            }
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Kafka 로 보내지 못한 이벤트는 DB 에 남겨 두고 다음 차례에 다시 보낸다: {}", exception.toString());
        }

        // Kafka 가 받았다고 답한 것만 지운다. 답을 못 받았거나 지우기 전에 앱이 죽으면 다음에 같은 이벤트를 또 보내게 되므로,
        // 받는 쪽(ProblemStatsService.applyOnce)이 같은 이벤트를 한 번만 반영한다.
        List<Long> sentIds = new ArrayList<>();
        for (int i = 0; i < sends.size(); i++) {
            CompletableFuture<?> send = sends.get(i);
            if (send.isDone() && !send.isCompletedExceptionally()) {
                sentIds.add(batch.get(i).getId());
            }
        }
        outboxEventRepository.deleteAllByIdInBatch(sentIds);
        return sentIds.size();
    }
}
