package Implementation.Catalog;

import Implementation.Domain.ClinicResource;
import Implementation.Domain.MedicalService;
import Implementation.Domain.TimeSlot;
import Implementation.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

public class ResourceCatalog {
    public Map<ClinicResource, Integer> getCapacities(UUID clinicID) {
        try (Connection connection = DatabaseConnection.connect()) {
            return readCapacities(connection, clinicID);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not load clinic resources.", e);
        }
    }

    public void setCapacity(UUID clinicID, ClinicResource resource, int capacity, LocalDateTime now) {
        if (capacity < 0 || capacity > resource.maximumCapacity()) {
            throw new IllegalArgumentException("Enter a valid capacity for " + resource.label() + ".");
        }
        String sql = """
            INSERT INTO ClinicResource (clinicID, resourceCode, capacity) VALUES (?, ?, ?)
            ON CONFLICT (clinicID, resourceCode) DO UPDATE SET capacity = excluded.capacity
            """;
        try {
            DatabaseConnection.writeTransaction(connection -> {
                if (peakUsage(connection, clinicID, resource, now, null, null) > capacity) {
                    throw new IllegalStateException("Existing bookings need more capacity for " + resource.label() + ".");
                }
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setString(1, clinicID.toString());
                    statement.setString(2, resource.name());
                    statement.setInt(3, capacity);
                    statement.executeUpdate();
                }
            });
        } catch (SQLException e) {
            throw new IllegalStateException("Could not update clinic resources.", e);
        }
    }

    public List<TimeSlot> filterSlots(List<TimeSlot> slots, Set<ClinicResource> required, UUID excludedAppointmentID) {
        if (required.isEmpty() || slots.isEmpty()) {
            return slots;
        }
        List<TimeSlot> available = new ArrayList<>();
        try (Connection connection = DatabaseConnection.connect()) {
            for (TimeSlot slot : slots) {
                if (findUnavailable(connection, slot.getClinicID(), slot.getStartDateTime(), slot.getEndDateTime(),
                        required, excludedAppointmentID) == null) {
                    available.add(slot);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not check clinic resource availability.", e);
        }
        return available;
    }

    public boolean isAvailable(UUID clinicID, LocalDateTime start, LocalDateTime end, Set<ClinicResource> required) {
        if (required.isEmpty()) {
            return true;
        }
        try (Connection connection = DatabaseConnection.connect()) {
            return findUnavailable(connection, clinicID, start, end, required, null) == null;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not check clinic resource availability.", e);
        }
    }

    public Set<ClinicResource> getReservations(UUID appointmentID) {
        try (Connection connection = DatabaseConnection.connect()) {
            return readReservations(connection, appointmentID);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not load appointment resources.", e);
        }
    }

    Set<ClinicResource> readReservations(Connection connection, UUID appointmentID) throws SQLException {
        String sql = "SELECT resourceCode FROM AppointmentResource WHERE appointmentID = ?";
        Set<ClinicResource> reservations = EnumSet.noneOf(ClinicResource.class);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointmentID.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    reservations.add(ClinicResource.valueOf(rows.getString("resourceCode")));
                }
            }
        }
        return reservations;
    }

    void requireAvailable(Connection connection, TimeSlot slot, Set<ClinicResource> required,
                          UUID excludedAppointmentID) throws SQLException {
        if (required.isEmpty()) {
            return;
        }
        ClinicResource unavailable = findUnavailable(connection, slot.getClinicID(), slot.getStartDateTime(),
                slot.getEndDateTime(), required, excludedAppointmentID);
        if (unavailable != null) {
            throw new IllegalStateException(unavailable.label() + " is unavailable for this appointment time.");
        }
    }

    void saveReservations(Connection connection, UUID appointmentID, Set<ClinicResource> required) throws SQLException {
        if (required.isEmpty()) {
            return;
        }
        String sql = """
            INSERT INTO AppointmentResource (appointmentID, resourceCode) VALUES (?, ?)
            ON CONFLICT (appointmentID, resourceCode) DO NOTHING
            """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointmentID.toString());
            for (ClinicResource resource : required) {
                statement.setString(2, resource.name());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private Map<ClinicResource, Integer> readCapacities(Connection connection, UUID clinicID) throws SQLException {
        String sql = "SELECT resourceCode, capacity FROM ClinicResource WHERE clinicID = ?";
        Map<ClinicResource, Integer> capacities = new EnumMap<>(ClinicResource.class);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, clinicID.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    capacities.put(ClinicResource.valueOf(rows.getString("resourceCode")), rows.getInt("capacity"));
                }
            }
        }
        return capacities;
    }

    private ClinicResource findUnavailable(Connection connection, UUID clinicID, LocalDateTime start,
                                           LocalDateTime end, Set<ClinicResource> required,
                                           UUID excludedAppointmentID) throws SQLException {
        Map<ClinicResource, Integer> capacities = readCapacities(connection, clinicID);
        for (ClinicResource resource : ClinicResource.values()) {
            if (!required.contains(resource)) {
                continue;
            }
            int capacity = capacities.getOrDefault(resource, 0);
            if (capacity == 0 || peakUsage(connection, clinicID, resource, start, end, excludedAppointmentID) >= capacity) {
                return resource;
            }
        }
        return null;
    }

    private int peakUsage(Connection connection, UUID clinicID, ClinicResource resource, LocalDateTime start,
                          LocalDateTime end, UUID excludedAppointmentID) throws SQLException {
        String sql = """
            SELECT t.startDateTime, t.endDateTime
            FROM AppointmentResource r
            JOIN Appointment a ON a.appointmentID = r.appointmentID
            JOIN TimeSlot t ON t.timeSlotID = a.timeSlotID
            WHERE r.resourceCode = ? AND t.clinicID = ? AND a.status <> 'CANCELLED'
              AND t.endDateTime > ? AND (? IS NULL OR t.startDateTime < ?)
              AND a.appointmentID IS NOT ?
            """;
        Map<LocalDateTime, Integer> changes = new TreeMap<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resource.name());
            statement.setString(2, clinicID.toString());
            statement.setString(3, start.toString());
            statement.setString(4, Objects.toString(end, null));
            statement.setString(5, Objects.toString(end, null));
            statement.setString(6, Objects.toString(excludedAppointmentID, null));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    changes.merge(LocalDateTime.parse(rows.getString("startDateTime")), 1, Integer::sum);
                    changes.merge(LocalDateTime.parse(rows.getString("endDateTime")), -1, Integer::sum);
                }
            }
        }
        // Simultaneous starts and ends are combined, so adjoining appointments can share a resource.
        int running = 0;
        int peak = 0;
        for (int change : changes.values()) {
            running += change;
            peak = Math.max(peak, running);
        }
        return peak;
    }
}
