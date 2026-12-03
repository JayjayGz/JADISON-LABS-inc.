package Implementation.UI;

import Implementation.Application.AppointmentController;
import Implementation.Application.PatientController;
import Implementation.Application.ProfessionalController;
import Implementation.Catalog.WaitlistCatalog.Entry;
import Implementation.Catalog.WaitlistCatalog.Match;
import Implementation.Catalog.WaitlistCatalog.Opening;
import Implementation.Domain.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;

public class WaitlistMenu {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");

    private final Scanner sc;
    private final SelectionHelper selection;
    private final AppointmentController appointments;
    private final ProfessionalController professionals;
    private final PatientController patients;

    public WaitlistMenu(Scanner sc, AppointmentController appointments,
                        ProfessionalController professionals, PatientController patients) {
        this.sc = sc;
        this.selection = new SelectionHelper(sc);
        this.appointments = appointments;
        this.professionals = professionals;
        this.patients = patients;
    }

    public void requestPlacement(Patient patient, HealthcareProfessional searchedProfessional,
                                 Clinic clinic, LocalDate searchedFrom, Referral referral) {
        UUID professionalID = null;
        Specialties specialty = null;
        if (referral != null) {
            HealthcareProfessional requested = referral.getRequestedProfessional();
            professionalID = requested == null ? null : requested.getProfessionalID();
            specialty = referral.getRequestedSpecialty();
        } else {
            String target = selection.select("Join the waitlist by:",
                    List.of("Specific professional", "Specialty", "Date range only"), option -> option);
            if (target == null) {
                return;
            }
            if (target.equals("Specific professional")) {
                HealthcareProfessional professional = searchedProfessional == null
                        ? selection.selectProfessional(professionals.getAllProfessionals())
                        : searchedProfessional;
                if (professional == null) {
                    return;
                }
                professionalID = professional.getProfessionalID();
            } else if (target.equals("Specialty")) {
                specialty = selection.select("Select a specialty:", List.of(Specialties.values()), Specialties::name);
                if (specialty == null) {
                    return;
                }
            }
        }

        String startDefault = searchedFrom == null ? "no earliest date" : searchedFrom.toString();
        System.out.print("Earliest date (yyyy-MM-dd, Enter for " + startDefault + "): ");
        LocalDate start = selection.readOptionalDate();
        System.out.print("Latest date (yyyy-MM-dd, Enter for no latest date): ");
        LocalDate end = selection.readOptionalDate();
        if (!sc.hasNextLine()) {
            return;
        }
        System.out.print("Save this waitlist request? (yes/no): ");
        if (sc.nextLine().trim().equalsIgnoreCase("yes")) {
            try {
                appointments.requestWaitlistPlacement(patient, professionalID, specialty,
                        clinic == null ? null : clinic.getClinicID(), start == null ? searchedFrom : start, end, referral);
                System.out.println("Waitlist request saved.");
            } catch (RuntimeException e) {
                System.out.println("Could not save waitlist request: " + e.getMessage());
            }
        }
    }

    public void runStaff() {
        String staffPassword = System.getenv("JADISON_STAFF_PASSWORD");
        if (staffPassword == null || staffPassword.isBlank()) {
            System.out.println("Waitlist staff access is unavailable. Set JADISON_STAFF_PASSWORD before launching the app.");
            return;
        }
        System.out.print("Staff password: ");
        if (!sc.hasNextLine() || !staffPassword.equals(sc.nextLine())) {
            System.out.println("Staff access denied.");
            return;
        }

        while (true) {
            System.out.println("""
                Staff waitlist
                1. Offer a cancelled slot by phone
                2. Change waitlist priority
                0. Back
                """);
            try {
                switch (selection.readChoice(2)) {
                    case 1 -> offerSlot();
                    case 2 -> changePriority();
                    case 0 -> {
                        return;
                    }
                }
            } catch (RuntimeException e) {
                System.out.println("Waitlist operation failed: " + e.getMessage());
            }
        }
    }

    private void offerSlot() {
        String medicalService = selection.selectMedicalService();
        if (medicalService == null) {
            return;
        }
        List<Match> matches = appointments.findWaitlistMatches(medicalService);
        if (matches.isEmpty()) {
            System.out.println("No open cancelled slots match the waitlist for " + medicalService + ".");
            return;
        }
        List<Opening> openings = matches.stream().map(Match::opening).distinct().toList();
        Opening opening = selection.select("Select an opening:", openings, slot ->
                slot.start().format(DATE_TIME) + " to " + slot.end().format(DATE_TIME)
                        + " | " + slot.professional() + " | " + slot.clinic());
        if (opening == null) {
            return;
        }
        LinkedHashMap<UUID, Match> candidates = new LinkedHashMap<>();
        for (Match match : matches) {
            if (match.opening().equals(opening)) {
                candidates.putIfAbsent(match.entry().patientID(), match);
            }
        }
        Match match = selection.select("Select a patient to call (highest priority first):",
                List.copyOf(candidates.values()), candidate -> describe(candidate.entry()));
        if (match == null) {
            return;
        }

        String outcome = selection.select("Record the outcome of the phone offer:",
                List.of("Accepted", "Declined"), option -> option);
        if ("Accepted".equals(outcome)) {
            Patient patient = patients.findPatientByID(match.entry().patientID());
            Appointment appointment = appointments.acceptWaitlistOffer(match, patient, medicalService);
            System.out.println("Appointment requested. ID: " + appointment.getAppointmentID());
        } else if ("Declined".equals(outcome)) {
            String action = selection.select("What should happen to this waitlist request?",
                    List.of("Keep on waitlist", "Remove from waitlist"), option -> option);
            if (action != null) {
                appointments.declineWaitlistOffer(match, action.equals("Remove from waitlist"));
                System.out.println("Decline recorded.");
            }
        }
    }

    private void changePriority() {
        Entry entry = selection.select("Select a waitlist request:", appointments.getWaitlistEntries(), this::describe);
        if (entry != null) {
            System.out.print("Enter priority from 0 (normal) to 9 (highest): ");
            if (sc.hasNextLine()) {
                String input = sc.nextLine().trim();
                if (!input.matches("[0-9]")) {
                    throw new IllegalArgumentException("Priority must be a number from 0 to 9.");
                }
                appointments.changeWaitlistPriority(entry.id(), Integer.parseInt(input));
                System.out.println("Priority updated.");
            }
        }
    }

    private String describe(Entry entry) {
        List<String> preferences = new ArrayList<>();
        if (entry.preferredProfessional() != null) {
            preferences.add(entry.preferredProfessional());
        }
        if (entry.specialty() != null) {
            preferences.add(entry.specialty());
        }
        if (entry.preferredClinic() != null) {
            preferences.add(entry.preferredClinic());
        }
        if (entry.startDate() != null) {
            preferences.add("from " + entry.startDate());
        }
        if (entry.endDate() != null) {
            preferences.add("through " + entry.endDate());
        }
        String phone = entry.phone() == null || entry.phone().isBlank() ? "phone not provided" : entry.phone();
        return entry.patientName() + " | " + phone + " | priority " + entry.priority()
                + " | " + String.join(", ", preferences);
    }
}
