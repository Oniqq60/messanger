package com.messenger.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic userEventsTopic() {
        return TopicBuilder.name("user.events")
                .partitions(3)
                .replicas(1)  // В прода: 3
                .config("retention.ms", "604800000") // 7 дней
                .build();
    }

    @Bean
    public NewTopic userEventsDlqTopic() {
        return TopicBuilder.name("user.events.dlq")
                .partitions(3)
                .replicas(1)  // В прода: 3
                .config("retention.ms", "2592000000") // 30 дней
                .build();
    }
}