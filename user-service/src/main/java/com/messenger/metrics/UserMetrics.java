package com.messenger.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Slf4j
public class UserMetrics {

    private final MeterRegistry meterRegistry;

    // === Counters ===
    private final Counter registrationCounter;
    private final Counter loginSuccessCounter;
    private final Counter loginFailureCounter;
    private final Counter tokenRefreshCounter;
    private final Counter logoutCounter;

    // === Timers ===
    private final Timer registrationTimer;
    private final Timer loginTimer;
    private final Timer profileLoadTimer;

    // === Gauges ===
    private final AtomicLong activeSessionsGauge = new AtomicLong(0);

    // ✅ ЯВНЫЙ КОНСТРУКТОР ДЛЯ SPRING (вместо @RequiredArgsConstructor)
    public UserMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;

        // Counters
        this.registrationCounter = meterRegistry.counter(
                "user.registration.count", "service", "user-service"
        );
        this.loginSuccessCounter = meterRegistry.counter(
                "user.login.success.count", "service", "user-service"
        );
        this.loginFailureCounter = meterRegistry.counter(
                "user.login.failure.count", "service", "user-service"
        );
        this.tokenRefreshCounter = meterRegistry.counter(
                "user.token.refresh.count", "service", "user-service"
        );
        this.logoutCounter = meterRegistry.counter(
                "user.logout.count", "service", "user-service"
        );

        // Timers
        this.registrationTimer = meterRegistry.timer(
                "user.registration.duration", "service", "user-service"
        );
        this.loginTimer = meterRegistry.timer(
                "user.login.duration", "service", "user-service"
        );
        this.profileLoadTimer = meterRegistry.timer(
                "user.profile.load.duration", "service", "user-service"
        );

        // Gauges
        meterRegistry.gauge(
                "user.sessions.active",
                Tags.of("service", "user-service"),
                activeSessionsGauge,
                AtomicLong::doubleValue
        );

        log.info("✅ UserMetrics initialized");
    }

    // === Методы для записи метрик ===
    public void recordRegistration() {
        registrationCounter.increment();
    }

    public void recordRegistration(long durationMs) {
        registrationCounter.increment();
        registrationTimer.record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordLoginSuccess() {
        loginSuccessCounter.increment();
    }

    public void recordLoginFailure() {
        loginFailureCounter.increment();
    }

    public void recordLogin(long durationMs, boolean success) {
        loginTimer.record(durationMs, TimeUnit.MILLISECONDS);
        if (success) {
            loginSuccessCounter.increment();
        } else {
            loginFailureCounter.increment();
        }
    }

    public void recordTokenRefresh() {
        tokenRefreshCounter.increment();
    }

    public void recordLogout() {
        logoutCounter.increment();
    }

    public void recordProfileLoad(long durationMs) {
        profileLoadTimer.record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void incrementActiveSessions() {
        activeSessionsGauge.incrementAndGet();
    }

    public void decrementActiveSessions() {
        activeSessionsGauge.decrementAndGet();
    }
}