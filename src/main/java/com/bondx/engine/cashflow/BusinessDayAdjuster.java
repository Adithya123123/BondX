package com.bondx.engine.cashflow;

import com.bondx.domain.enums.BusinessDayConvention;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * Adjusts payment dates across weekends and optional market holiday calendars.
 */
@Component
public class BusinessDayAdjuster {

    public LocalDate adjust(LocalDate date, BusinessDayConvention convention) {
        return adjust(date, convention, Collections.emptySet());
    }

    public LocalDate adjust(LocalDate date, BusinessDayConvention convention, Set<LocalDate> holidays) {
        Objects.requireNonNull(date, "date is required");
        Objects.requireNonNull(convention, "businessDayConvention is required");
        Set<LocalDate> holidaySet = holidays == null ? Collections.emptySet() : holidays;

        if (convention == BusinessDayConvention.UNADJUSTED || isBusinessDay(date, holidaySet)) {
            return date;
        }

        return switch (convention) {
            case UNADJUSTED -> date;
            case FOLLOWING -> stepForward(date, holidaySet);
            case PRECEDING -> stepBackward(date, holidaySet);
            case MODIFIED_FOLLOWING -> {
                LocalDate forward = stepForward(date, holidaySet);
                yield forward.getMonth() == date.getMonth() ? forward : stepBackward(date, holidaySet);
            }
        };
    }

    public boolean isBusinessDay(LocalDate date, Set<LocalDate> holidays) {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY && !holidays.contains(date);
    }

    private LocalDate stepForward(LocalDate date, Set<LocalDate> holidays) {
        LocalDate cursor = date;
        while (!isBusinessDay(cursor, holidays)) {
            cursor = cursor.plusDays(1);
        }
        return cursor;
    }

    private LocalDate stepBackward(LocalDate date, Set<LocalDate> holidays) {
        LocalDate cursor = date;
        while (!isBusinessDay(cursor, holidays)) {
            cursor = cursor.minusDays(1);
        }
        return cursor;
    }
}
