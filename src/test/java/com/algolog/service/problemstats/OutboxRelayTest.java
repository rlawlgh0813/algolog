// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.service.problemstats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.algolog.repository.outbox.OutboxEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OutboxRelayTest {

    @Test
    @DisplayName("아직 보내지 못한 이벤트 수를 세어 지표로 내보낸다")
    void pendingEventsAreMeasured() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        when(repository.count()).thenReturn(7L);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxRelay relay = new OutboxRelay(repository, null, registry);
        relay.registerPendingGauge();

        relay.countPending();

        assertThat(registry.get("algolog.outbox.pending").gauge().value()).isEqualTo(7);
    }
}
