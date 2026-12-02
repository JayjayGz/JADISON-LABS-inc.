package Implementation.Application;

import Implementation.Catalog.ClinicCatalog;
import Implementation.Catalog.HealthcareProfessionalCatalog;
import Implementation.Domain.Clinic;
import Implementation.Domain.HealthcareProfessional;
import Implementation.Domain.Specialties;
import Implementation.Domain.TimeSlot;

import java.io.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

public class AvailabilityFileManager {
    private final HealthcareProfessionalCatalog professionalCatalog;
    private final ClinicCatalog clinicCatalog;

    public AvailabilityFileManager(HealthcareProfessionalCatalog professionalCatalog, ClinicCatalog clinicCatalog) {
        this.professionalCatalog = professionalCatalog;
        this.clinicCatalog = clinicCatalog;
    }

    public void importAvailability(String filePath){

        try (BufferedReader b = new BufferedReader(new FileReader(filePath))){
            String line;
            b.readLine();

            int lineNumber = 1;

            while((line = b.readLine()) != null){
                lineNumber++;

                if (line.isBlank()){
                    continue;
                }

                try {
                    String[] data = line.split(",", -1);

                    if (data.length != 8) {
                        throw new IllegalArgumentException("Expected 8 columns.");
                    }

                    UUID professionalID = UUID.fromString(data[0].trim());
                    String firstName = data[1].trim();
                    String lastName = data[2].trim();
                    Specialties specialty = Specialties.valueOf(data[3].trim());
                    LocalDate date = LocalDate.parse(data[4].trim());
                    LocalTime startTime = LocalTime.parse(data[5].trim());
                    LocalTime endTime = LocalTime.parse(data[6].trim());
                    UUID clinicID = UUID.fromString(data[7].trim());

                    Clinic clinic = clinicCatalog.findByID(clinicID);

                    if (clinic == null) {
                        throw new IllegalArgumentException(
                                "Clinic not found: " + clinicID
                        );
                    }

                    // Create the time slot
                    TimeSlot timeSlot = new TimeSlot(
                            date.atTime(startTime),
                            date.atTime(endTime),
                            clinic
                    );

                    // Look up if professional already exists
                    HealthcareProfessional professional = professionalCatalog.getAll()
                            .stream()
                            .filter(p -> professionalID.equals(p.getProfessionalID()))
                            .findFirst()
                            .orElse(null);

                    // If professional is not there, add it to the catalog
                    if (professional == null) {
                        professional = new HealthcareProfessional(professionalID, firstName, lastName, specialty);
                        professional.getSchedule().addTimeSlot(timeSlot);
                        professionalCatalog.add(professional);
                    } else {
                        boolean alreadyExists = professional.getSchedule().getTimeSlots().stream()
                                .anyMatch(slot -> clinicID.equals(slot.getClinicID())
                                        && timeSlot.getStartDateTime().equals(slot.getStartDateTime())
                                        && timeSlot.getEndDateTime().equals(slot.getEndDateTime()));

                        if (alreadyExists) {
                            continue;
                        }

                        professional.getSchedule().addTimeSlot(timeSlot);
                        professionalCatalog.addTimeSlots(professionalID, List.of(timeSlot));
                    }
                } catch (IllegalArgumentException | DateTimeParseException e) {
                    System.out.println("Skipped line " + lineNumber + ": " + e.getMessage());
                }
            }

        }
        catch (IOException e) {
            throw new IllegalStateException("Could not read CSV file: " + e.getMessage(), e);
        }
    }


    public void exportAvailability(String filePath) {
        try{
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(filePath))) {
                writer.write("professionalID,firstName,lastName,specialty,date,start,end,clinicID");
                writer.newLine();

                for (HealthcareProfessional hp : professionalCatalog.getAll()) {
                    for (TimeSlot slot : hp.getSchedule().getTimeSlots()) {
                        writer.write(
                                hp.getProfessionalID() + "," +
                                    hp.getFirstName() + ","
                                        + hp.getLastName() + ","
                                        + hp.getSpecialty().name() + ","
                                        + slot.getStartDateTime().toLocalDate() + ","
                                        + slot.getStartDateTime().toLocalTime() + ","
                                        + slot.getEndDateTime().toLocalTime() + ","
                                        + slot.getClinicID()
                        );
                        writer.newLine();
                    }
                }
            }

        } catch (IOException e) {
        throw new IllegalStateException("Could not export CSV file: " + e.getMessage(), e);
    }
    }
}
