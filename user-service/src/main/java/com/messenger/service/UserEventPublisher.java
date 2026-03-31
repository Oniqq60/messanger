package com.messenger.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.messenger.entity.User;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserEventPublisher {
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.audit.kafka-topic:user.events}")
    private String mainTopic;

    @Value("${app.audit.kafka.dlq-topic:user.events.dlq}")
    private String dlqTopic;

    @CircuitBreaker(name = "kafka", fallbackMethod = "fallbackToDLQ")
    @Retry(name = "kafka")
    public void publishUserRegistered(User user) {
        Map<String, Object> event = buildCloudEvent("user.registered", user);
        // ✅ ИСПРАВЛЕНО: Асинхронная отправка с обработкой CompletableFuture
        sendAsyncWithConfirmation(mainTopic, user.getId().toString(), event, "user.registered", user.getId());
    }

    // ✅ ИСПРАВЛЕНО: Асинхронная отправка
    private void sendAsyncWithConfirmation(String topic, String key, Map<String, Object> payload,
                                           String eventType, UUID userId) {
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(topic, key, payload);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("❌ Kafka send failed asynchronously: eventType={}, userId={}", eventType, userId, ex);
                // Отправляем в DLQ при ошибке
                sendToDLQ(eventType, userId, buildEventData(findUserById(userId)), ex.getClass().getSimpleName());
            } else {
                log.debug("✅ Event sent asynchronously: topic={}, key={}, offset={}",
                        topic, key, result.getRecordMetadata().offset());
            }
        });
    }

    // ✅ Метод для поиска пользователя (добавь UserRepository)
    private User findUserById(UUID userId) {
        // Заглушка - в реальности注入 UserRepository
        return null;
    }

    @CircuitBreaker(name = "kafka", fallbackMethod = "fallbackToDLQ")
    @Retry(name = "kafka")
    private void sendWithConfirmation(String topic, String key, Map<String, Object> payload,
                                      String eventType, UUID userId) {
        try {
            SendResult<String, Object> result = kafkaTemplate.send(topic, key, payload)
                    .get(5, TimeUnit.SECONDS);
            log.debug("✅ Event sent: topic={}, key={}, offset={}",
                    topic, key, result.getRecordMetadata().offset());
        } catch (java.util.concurrent.TimeoutException e) {
            log.error("⏱ Kafka send timeout: eventType={}, userId={}", eventType, userId, e);
            throw new RuntimeException("Kafka timeout", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("⚠️ Kafka send interrupted: eventType={}, userId={}", eventType, userId, e);
            throw new RuntimeException("Kafka interrupted", e);
        } catch (java.util.concurrent.ExecutionException e) {
            log.error("❌ Kafka send failed: eventType={}, userId={}", eventType, userId, e.getCause());
            throw new RuntimeException("Kafka send failed", e.getCause());
        } catch (Exception e) {
            log.error("💥 Unexpected error: eventType={}, userId={}", eventType, userId, e);
            throw e;
        }
    }

    private void fallbackToDLQ(String eventType, User user, Throwable ex) {
        log.warn("🔄 Circuit breaker triggered, sending to DLQ: userId={}, reason={}",
                user.getId(), ex.getClass().getSimpleName());
        sendToDLQ(eventType, user.getId(), buildEventData(user), ex.getClass().getSimpleName());
    }

    private void sendToDLQ(String type, UUID userId, Map<String, Object> data, String reason) {
        try {
            Map<String, Object> dlqEvent = Map.of(
                    "originalType", type,
                    "userId", userId.toString(),
                    "failedAt", Instant.now().toString(),
                    "failureReason", reason,
                    "originalData", data
            );

            kafkaTemplate.send(dlqTopic, userId.toString(), dlqEvent)
                    .get(3, TimeUnit.SECONDS);

            log.warn("📦 Event sent to DLQ: type={}, userId={}, reason={}", type, userId, reason);

        } catch (Exception e) {
            log.error("🚨 CRITICAL: Failed to send to DLQ for user={} event={}", userId, type, e);
        }
    }

    private Map<String, Object> buildCloudEvent(String type, User user) {
        return Map.of(
                "id", UUID.randomUUID().toString(),
                "source", "user-service",
                "type", type,
                "specversion", "1.0",
                "time", Instant.now().toString(),
                "subject", user.getId().toString(),
                "data", buildEventData(user)
        );
    }

    private Map<String, Object> buildEventData(User user) {
        return Map.of(
                "phone", user.getPhone(),
                "username", user.getUsername(),
                "createdAt", user.getCreatedAt()
        );
    }
}