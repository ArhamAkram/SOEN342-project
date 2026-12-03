package ats.calendar.ical;

import ats.calendar.CalendarEvent;
import ats.calendar.CalendarGateway;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Writes calendar events as an iCalendar (.ics) file, RFC 5545 at a basic level:
 * one VCALENDAR holding one VEVENT per event, times in UTC, CRLF line ends,
 * escaped text and lines folded at 75 octets. Such a file can be imported into
 * Google Calendar, Apple Calendar or Outlook.
 */
public final class ICalFileGateway implements CalendarGateway {
    static final String PRODUCT_ID = "-//SOEN 342//Appointment Tracking System//EN";
    private static final DateTimeFormatter UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final String CRLF = "\r\n";
    private static final int MAX_LINE_OCTETS = 75;

    private final Clock clock;

    /** @param clock gives the creation time stamp and the clinic's time zone */
    public ICalFileGateway(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public void export(String calendarName, List<CalendarEvent> events, Path target) throws IOException {
        if (!target.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".ics")) {
            throw new IllegalArgumentException("A calendar export file must have the .ics extension");
        }
        try (Writer writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            writer.write(format(calendarName, events));
        }
    }

    /** The whole calendar as iCalendar text. */
    String format(String calendarName, List<CalendarEvent> events) {
        String stamp = UTC_STAMP.format(ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC));
        StringBuilder out = new StringBuilder();
        line(out, "BEGIN:VCALENDAR");
        line(out, "VERSION:2.0");
        line(out, "PRODID:" + PRODUCT_ID);
        line(out, "CALSCALE:GREGORIAN");
        line(out, "METHOD:PUBLISH");
        line(out, "X-WR-CALNAME:" + escape(calendarName));
        for (CalendarEvent event : events) {
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + escape(event.uid()));
            line(out, "DTSTAMP:" + stamp);
            line(out, "DTSTART:" + utc(event.start()));
            line(out, "DTEND:" + utc(event.end()));
            line(out, "SUMMARY:" + escape(event.summary()));
            if (event.description() != null && !event.description().isBlank()) {
                line(out, "DESCRIPTION:" + escape(event.description()));
            }
            if (event.location() != null && !event.location().isBlank()) {
                line(out, "LOCATION:" + escape(event.location()));
            }
            line(out, "STATUS:CONFIRMED");
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString();
    }

    private String utc(LocalDateTime clinicTime) {
        return UTC_STAMP.format(clinicTime.atZone(clock.getZone()).withZoneSameInstant(ZoneOffset.UTC));
    }

    /** RFC 5545 section 3.3.11: escape backslash, semicolon, comma and line breaks in text values. */
    static String escape(String text) {
        return text.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n")
                .replace("\r", "\\n");
    }

    /** Appends one content line, folded so that no line is longer than 75 octets (RFC 5545 section 3.1). */
    private static void line(StringBuilder out, String content) {
        int octets = 0;
        for (int i = 0; i < content.length(); ) {
            int codePoint = content.codePointAt(i);
            int size = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (octets + size > MAX_LINE_OCTETS) {
                out.append(CRLF).append(' ');
                octets = 1; // the leading space counts towards the next line
            }
            out.appendCodePoint(codePoint);
            octets += size;
            i += Character.charCount(codePoint);
        }
        out.append(CRLF);
    }
}
