package Implementation.Application;

import Implementation.Domain.AppointmentStatus;

import java.time.Instant;
import java.util.UUID;

public record CalendarEvent(UUID uid, Instant start, Instant end, AppointmentStatus status) {
}
