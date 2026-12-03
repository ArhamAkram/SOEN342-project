package ats.calendar;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * One entry of an exported calendar, in the clinic's local time. It carries only
 * what may leave the system: no RAMQ number, insurance detail or medical information.
 */
public record CalendarEvent(String uid, LocalDateTime start, LocalDateTime end, String summary,
                            String description, String location) {
    public CalendarEvent {
        Objects.requireNonNull(uid);
        Objects.requireNonNull(start);
        Objects.requireNonNull(end);
        Objects.requireNonNull(summary);
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("A calendar event must end after it starts");
        }
    }
}
