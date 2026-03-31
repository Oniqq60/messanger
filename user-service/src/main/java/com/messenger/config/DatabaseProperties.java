package com.messenger.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Data
@Validated
@ConfigurationProperties(prefix = "app.database")
public class DatabaseProperties {

    @NotBlank
    private String url;

    @NotBlank
    private String username;

    @NotBlank
    private String password;

    @NotNull
    private String driverClassName = "org.postgresql.Driver";

    @Min(2)
    @Max(100)
    private int maxPoolSize = 20;

    @Min(1)
    @Max(20)
    private int minIdle = 5;

    @NotNull
    private Duration connectionTimeout = Duration.ofSeconds(20);

    @NotNull
    private Duration idleTimeout = Duration.ofMinutes(5);

    @NotNull
    private Duration maxLifetime = Duration.ofMinutes(30);

    @NotNull
    private Duration leakDetectionThreshold = Duration.ofMinutes(1);
}