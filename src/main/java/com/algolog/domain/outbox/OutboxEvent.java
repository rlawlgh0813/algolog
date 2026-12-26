// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.domain.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Kafka 로 보낼 이벤트. 풀이를 저장하는 트랜잭션 안에서 함께 저장하고, 보낸 뒤에 지운다.
@Getter
@Entity
@Table(name = "outbox_events")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String messageKey;

    @Column(nullable = false, length = 1000)
    private String payload;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public OutboxEvent(String messageKey, String payload) {
        this.messageKey = messageKey;
        this.payload = payload;
        this.createdAt = LocalDateTime.now();
    }
}
