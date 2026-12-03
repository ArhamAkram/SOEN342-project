package ats.calendar;

import ats.calendar.ical.ICalFileGateway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ICalFileGatewayTest {
    private static final ZoneId ZONE = ZoneId.of("America/Toronto");
    private final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 3, 9, 0).atZone(ZONE).toInstant(), ZONE);
    private final CalendarGateway gateway = new ICalFileGateway(clock);

    @Test
    void textIsEscapedAndLongLinesAreFolded(@TempDir Path dir) throws Exception {
        CalendarEvent event = new CalendarEvent("A1@ats.clinic",
                LocalDateTime.of(2026, 7, 6, 9, 0), LocalDateTime.of(2026, 7, 6, 9, 30),
                "Visit; bring forms, please",
                "A long description that has to be folded because it is much longer than seventy-five octets, é included.",
                "Clinic");
        Path file = dir.resolve("one.ics");

        gateway.export("Test, calendar", List.of(event), file);

        String ics = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(ics.contains("SUMMARY:Visit\\; bring forms\\, please\r\n"));
        assertTrue(ics.contains("X-WR-CALNAME:Test\\, calendar\r\n"));
        assertTrue(ics.contains("DTSTAMP:20261203T140000Z\r\n"));
        // In July Toronto is on daylight time (UTC-4).
        assertTrue(ics.contains("DTSTART:20260706T130000Z\r\n"));
        String unfolded = ics.replace("\r\n ", "");
        assertTrue(unfolded.contains("seventy-five octets\\, é included."));
        for (String line : ics.split("\r\n")) {
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 75);
        }
    }

    @Test
    void anEmptyCalendarIsStillAValidFile(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("empty.ics");

        gateway.export("Nothing", List.of(), file);

        List<String> lines = List.of(Files.readString(file).split("\r\n"));
        assertEquals("BEGIN:VCALENDAR", lines.get(0));
        assertEquals("END:VCALENDAR", lines.get(lines.size() - 1));
    }
}
