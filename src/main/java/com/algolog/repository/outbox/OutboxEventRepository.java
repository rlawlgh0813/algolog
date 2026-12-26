// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.repository.outbox;

import com.algolog.domain.outbox.OutboxEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    // 쌓인 순서대로 한 번에 100건까지
    List<OutboxEvent> findTop100ByOrderByIdAsc();
}
