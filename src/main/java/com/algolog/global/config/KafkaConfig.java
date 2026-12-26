// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.global.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

// algolog.stats.mode 가 kafka 일 때만 켠다. sync 일 때는 Kafka 에 접속하지 않는다.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "algolog.stats.mode", havingValue = "kafka")
public class KafkaConfig {

    public static final String SOLUTION_RECORD_TOPIC = "algolog.solution-record-changed";

    // 앱이 뜰 때 토픽이 없으면 만든다. 브로커가 한 대라 복제본은 1개다.
    @Bean
    public NewTopic solutionRecordTopic() {
        return TopicBuilder.name(SOLUTION_RECORD_TOPIC).partitions(3).replicas(1).build();
    }
}
