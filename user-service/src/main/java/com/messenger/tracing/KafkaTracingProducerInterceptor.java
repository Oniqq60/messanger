package com.messenger.tracing;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class KafkaTracingProducerInterceptor implements ProducerInterceptor<Object, Object> {

    @Override
    public ProducerRecord<Object, Object> onSend(ProducerRecord<Object, Object> record) {
        // ✅ Добавляем trace-id в headers
        String traceId = MDC.get("trace_id");
        if (traceId != null && !traceId.equals("N/A")) {
            record.headers().add("trace_id", traceId.getBytes());
            log.debug("Added trace_id to Kafka message: {}", traceId);
        }
        return record;
    }

    @Override
    public void onAcknowledgement(RecordMetadata metadata, Exception exception) {
        if (exception != null) {
            log.error("Kafka message acknowledgement failed", exception);
        }
    }

    @Override
    public void close() {}

    @Override
    public void configure(java.util.Map<String, ?> configs) {}
}