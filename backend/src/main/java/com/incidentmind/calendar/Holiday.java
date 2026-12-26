package com.incidentmind.calendar;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** A day without work. The clock of normal incidents stands still. */
@Entity
@Table(name = "holidays")
public class Holiday {

    @Id
    private LocalDate day;

    private String name;

    protected Holiday() {}

    public Holiday(LocalDate day, String name) {
        this.day = day;
        this.name = name;
    }

    public LocalDate getDay() {
        return day;
    }

    public String getName() {
        return name;
    }
}
