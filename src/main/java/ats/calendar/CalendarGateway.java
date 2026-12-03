package ats.calendar;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Gateway to an external calendar format (Gateway pattern). The domain and the
 * controllers know only this interface; the iCalendar details stay behind it,
 * so another format or library can be used without touching them.
 */
public interface CalendarGateway {
    /**
     * Writes the events as one calendar file.
     *
     * @param calendarName the name calendar applications show for the imported calendar
     */
    void export(String calendarName, List<CalendarEvent> events, Path target) throws IOException;
}
