package com.messenger.interceptor;  // ✅ Правильный пакет!

import io.grpc.*;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;
import java.util.UUID;

@Component
@GrpcGlobalServerInterceptor
@Slf4j
public class GrpcLoggingInterceptor implements ServerInterceptor {

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next
    ) {
        // ✅ Генерируем trace-id для каждого запроса
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        // ✅ Добавляем trace-id в ответные заголовки
        headers.put(Metadata.Key.of("trace_id", Metadata.ASCII_STRING_MARSHALLER), traceId);

        log.info("📥 gRPC request started: method={}, trace_id={}",
                call.getMethodDescriptor().getFullMethodName(), traceId);

        long startTime = System.currentTimeMillis();

        // ✅ Оборачиваем ServerCall для логирования статуса
        ServerCall<ReqT, RespT> wrappedCall = new ForwardingServerCall.SimpleForwardingServerCall<>(call) {
            @Override
            public void close(Status status, Metadata trailers) {
                long duration = System.currentTimeMillis() - startTime;

                if (status.isOk()) {
                    log.info("✅ gRPC request completed: method={}, trace_id={}, status={}, duration={}ms",
                            call.getMethodDescriptor().getFullMethodName(), traceId, status.getCode(), duration);
                } else {
                    log.error("❌ gRPC request failed: method={}, trace_id={}, status={}, duration={}ms",
                            call.getMethodDescriptor().getFullMethodName(), traceId, status.getCode(), duration);
                }

                MDC.clear();
                super.close(status, trailers);
            }
        };

        // ✅ Возвращаем listener с логированием
        return new ForwardingServerCallListener.SimpleForwardingServerCallListener<ReqT>(
                next.startCall(wrappedCall, headers)
        ) {
            @Override
            public void onMessage(ReqT message) {
                log.debug("📨 Received message for trace_id={}", traceId);
                super.onMessage(message);
            }

            @Override
            public void onHalfClose() {
                log.debug("✅ Client half-close for trace_id={}", traceId);
                super.onHalfClose();
            }

            @Override
            public void onCancel() {
                log.warn("⚠️ Call cancelled for trace_id={}", traceId);
                MDC.clear();
                super.onCancel();
            }

            @Override
            public void onComplete() {
                log.debug("✅ Call completed for trace_id={}", traceId);
                MDC.clear();
                super.onComplete();
            }

            @Override
            public void onReady() {
                super.onReady();
            }
        };
    }
}