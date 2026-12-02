package Implementation.Infrastructure;

import Implementation.Application.CalendarEvent;
import Implementation.Application.CalendarExportGateway;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class ICalendarExportGateway implements CalendarExportGateway {
    private static final DateTimeFormatter UTC_DATE_TIME =
            DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final String CRLF = "\r\n";

    @Override
    public String generateCalendar(List<CalendarEvent> events, Instant exportedAt) {
        StringBuilder calendar = new StringBuilder();
        calendar.append("BEGIN:VCALENDAR").append(CRLF)
                .append("VERSION:2.0").append(CRLF)
                .append("PRODID:-//JADISON LABS//Appointment Calendar Export//EN").append(CRLF);

        String stamp = UTC_DATE_TIME.format(exportedAt);
        for (CalendarEvent event : events) {
            String status = switch (event.status()) {
                case REQUESTED -> "TENTATIVE";
                case CONFIRMED -> "CONFIRMED";
                case CANCELLED -> throw new IllegalArgumentException("Cancelled appointments cannot be exported.");
            };

            calendar.append("BEGIN:VEVENT").append(CRLF)
                    .append("UID:").append(event.uid()).append(CRLF)
                    .append("DTSTAMP:").append(stamp).append(CRLF)
                    .append("DTSTART:").append(UTC_DATE_TIME.format(event.start())).append(CRLF)
                    .append("DTEND:").append(UTC_DATE_TIME.format(event.end())).append(CRLF)
                    .append("SUMMARY:Appointment").append(CRLF)
                    .append("STATUS:").append(status).append(CRLF)
                    .append("END:VEVENT").append(CRLF);
        }

        return calendar.append("END:VCALENDAR").append(CRLF).toString();
    }
}
