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
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /**
     * Настройки безопасности
     */
    private final Security security = new Security();

    /**
     * Настройки кэша
     */
    private final Cache cache = new Cache();

    /**
     * Настройки аудита
     */
    private final Audit audit = new Audit();

    @Data
    public static class Security {
        @NotBlank
        private String jwtIssuerUri;

        @NotBlank
        private String jwkSetUri;

        @Min(15)
        @Max(60)
        private int accessTokenTtlMinutes = 15;

        @Min(1)
        @Max(90)
        private int refreshTokenTtlDays = 30;

        @Min(3)
        @Max(10)
        private int passwordMinLength = 8;

        @NotNull
        private Boolean enableEnumerationProtection = true;
    }

    @Data
    public static class Cache {
        @NotNull
        private Duration profileTtl = Duration.ofMinutes(10);

        @Min(1)
        @Max(10000)
        private int maxCacheSize = 1000;

        @NotNull
        private Boolean enableCache = true;
    }

    @Data
    public static class Audit {
        @NotNull
        private Boolean enabled = true;

        @NotBlank
        private String kafkaTopic = "user.events";

        @Min(1)
        @Max(365)
        private int retentionDays = 90;
    }
}