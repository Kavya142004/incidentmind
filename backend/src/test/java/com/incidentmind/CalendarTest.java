package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;

import com.incidentmind.account.User;
import com.incidentmind.calendar.WorkingHours;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 25 December 2026 is a Friday and a holiday here. */
class CalendarTest extends ApiTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final WorkingHours HOURS = new WorkingHours(INDIA, LocalTime.of(9, 0), LocalTime.of(18, 0),
            Set.of(LocalDate.of(2026, 12, 25)));

    private static Instant at(String time) {
        return LocalDateTime.parse(time).atZone(INDIA).toInstant();
    }

    @ParameterizedTest
    @CsvSource({
        "2026-12-21T10:00, 3, 2026-12-21T13:00", // the same day
        "2026-12-21T17:00, 2, 2026-12-22T10:00", // over night
        "2026-12-21T03:00, 1, 2026-12-21T10:00", // reported at night
        "2026-12-24T17:00, 2, 2026-12-28T10:00", // holiday and weekend
        "2026-12-26T12:00, 9, 2026-12-28T18:00", // reported on Saturday
        "2026-12-21T09:00, 18, 2026-12-22T18:00", // two complete days
    })
    void addsWorkingHours(String from, int hours, String expected) {
        assertThat(HOURS.add(at(from), Duration.ofHours(hours))).isEqualTo(at(expected));
        assertThat(HOURS.between(at(from), at(expected))).isEqualTo(Duration.ofHours(hours));
    }

    @Test
    void nightsAndWeekendsAreNoWorkingTime() {
        assertThat(HOURS.between(at("2026-12-24T18:30"), at("2026-12-28T08:00"))).isZero();
        assertThat(HOURS.between(at("2026-12-22T12:00"), at("2026-12-22T11:00"))).isZero();
    }

    @Test
    void administratorsChangeHolidays() {
        var admin = account("admin", User.Role.admin, null);
        var asha = employee("asha");
        var day = Map.of("day", "2027-01-26", "name", "Republic Day");
        assertThat(asha.post("/calendar/holidays", day).status()).isEqualTo(403);
        assertThat(admin.post("/calendar/holidays", day).status()).isEqualTo(201);
        assertThat(admin.post("/calendar/holidays", day).status()).isEqualTo(409);
        assertThat(admin.post("/calendar/holidays", Map.of("day", "2027-13-01", "name", "x")).status()).isIn(400, 422);
        var calendar = asha.get("/calendar");
        assertThat(calendar.<String>read("$.holidays[0].name")).isEqualTo("Republic Day");
        assertThat(calendar.<String>read("$.zone")).isEqualTo("Asia/Kolkata");
        assertThat(admin.delete("/calendar/holidays/2027-01-26").status()).isEqualTo(204);
        assertThat(admin.delete("/calendar/holidays/2027-01-26").status()).isEqualTo(404);
        assertThat(asha.get("/calendar").<List<Object>>read("$.holidays")).isEmpty();
    }
}
