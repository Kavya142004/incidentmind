package com.incidentmind.calendar;

import com.incidentmind.common.AppSettings;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class CalendarService {

    private final HolidayRepository holidays;
    private final AppSettings settings;
    private volatile WorkingHours hours;

    public CalendarService(HolidayRepository holidays, AppSettings settings) {
        this.holidays = holidays;
        this.settings = settings;
    }

    /** The list of holidays changes almost never, so it stays in memory. */
    public WorkingHours hours() {
        if (hours == null) {
            var work = settings.work();
            var days = holidays.findAll().stream().map(Holiday::getDay).collect(Collectors.toSet());
            hours = new WorkingHours(work.zone(), work.start(), work.end(), days);
        }
        return hours;
    }

    public void changed() {
        hours = null;
    }
}
