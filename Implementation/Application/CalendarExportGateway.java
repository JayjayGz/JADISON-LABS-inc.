package Implementation.Application;

import java.time.Instant;
import java.util.List;

public interface CalendarExportGateway {
    String generateCalendar(List<CalendarEvent> events, Instant exportedAt);
}
