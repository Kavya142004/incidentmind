package com.incidentmind.common;

import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The values below "app:" in application.yml. A short secret stops the application at the start. */
@Validated
@ConfigurationProperties("app")
public record AppSettings(
        @Size(min = 32, message = "JWT_SECRET needs at least 32 characters") String jwtSecret,
        int accessTokenMinutes,
        int refreshTokenDays,
        boolean production,
        String staticDir,
        String demoPassword,
        int loginsPerMinute,
        Work work) {

    /** The working hours of the company. */
    public record Work(ZoneId zone, LocalTime start, LocalTime end) {}
}
