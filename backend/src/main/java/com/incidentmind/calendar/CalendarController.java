package com.incidentmind.calendar;

import com.incidentmind.account.AuditService;
import com.incidentmind.account.CurrentUser;
import com.incidentmind.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Working hours and holidays. Everybody can read them, administrators change the holidays. */
@RestController
@RequestMapping("/api/v1/calendar")
public class CalendarController {

    record HolidayIn(@NotNull LocalDate day, @NotBlank @Size(max = 80) String name) {}

    record HolidayOut(LocalDate day, String name) {}

    record CalendarOut(LocalTime start, LocalTime end, String zone, List<HolidayOut> holidays) {}

    private final HolidayRepository holidays;
    private final CalendarService calendar;
    private final CurrentUser current;
    private final AuditService audit;

    public CalendarController(HolidayRepository holidays, CalendarService calendar, CurrentUser current,
            AuditService audit) {
        this.holidays = holidays;
        this.calendar = calendar;
        this.current = current;
        this.audit = audit;
    }

    @GetMapping
    public CalendarOut read() {
        current.get();
        var hours = calendar.hours();
        var days = holidays.findAllByOrderByDay().stream().map(h -> new HolidayOut(h.getDay(), h.getName())).toList();
        return new CalendarOut(hours.start(), hours.end(), hours.zone().getId(), days);
    }

    @PostMapping("/holidays")
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayOut add(@Valid @RequestBody HolidayIn form) {
        var admin = current.admin();
        if (holidays.existsById(form.day)) {
            throw ApiException.conflict("This day is already a holiday.");
        }
        holidays.save(new Holiday(form.day, form.name.strip()));
        calendar.changed();
        audit.add(admin, "holiday.added", form.day.toString(), form.name.strip());
        return new HolidayOut(form.day, form.name.strip());
    }

    @DeleteMapping("/holidays/{day}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable LocalDate day) {
        var admin = current.admin();
        if (!holidays.existsById(day)) {
            throw ApiException.notFound("This day is not a holiday.");
        }
        holidays.deleteById(day);
        calendar.changed();
        audit.add(admin, "holiday.deleted", day.toString(), "");
    }
}
