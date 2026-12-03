package Implementation.UI;

import Implementation.Application.*;
import Implementation.Catalog.*;
import Implementation.Infrastructure.ICalendarExportGateway;
import Implementation.database.DatabaseInitializer;

import java.time.Clock;
import java.time.ZoneId;
import java.util.*;

public class Main {
    public static void main(String[] args) {
        DatabaseInitializer.initialize();

        ClinicCatalog clinics = new ClinicCatalog();
        HealthcareProfessionalCatalog professionals = new HealthcareProfessionalCatalog();
        PatientCatalog patients = new PatientCatalog();
        ReferralCatalog referrals = new ReferralCatalog(professionals);
        AppointmentCatalog appointments= new AppointmentCatalog(referrals);

        try (Scanner sc = new Scanner(System.in)) {
            Clock clinicClock = Clock.system(ZoneId.of("America/Toronto"));
            AppointmentController appointmentController = new AppointmentController(
                    professionals, clinics, appointments, new ICalendarExportGateway(), clinicClock, referrals
            );
            AvailabilityFileManager fileManager = new AvailabilityFileManager(professionals, clinics);

            ClinicController clinicController = new ClinicController(clinics, fileManager, clinicClock);
            ProfessionalController professionalController = new ProfessionalController(professionals);
            PatientController patientController = new PatientController(patients);

            AppointmentMenu appointmentMenu = new AppointmentMenu(sc, appointmentController, professionalController);

            ClinicMenu clinicMenu = new ClinicMenu(sc, clinicController);

            ProfessionalMenu professionalMenu = new ProfessionalMenu(sc, professionalController, clinicController, appointmentController, appointmentMenu);

            WaitlistMenu waitlistMenu = new WaitlistMenu(sc, appointmentController, professionalController, patientController);
            PatientMenu patientMenu = new PatientMenu(sc, patientController, professionalController,
                    appointmentController, appointmentMenu, waitlistMenu);

            MainMenu mainMenu = new MainMenu(sc, clinicMenu, professionalMenu, patientMenu, appointmentMenu, waitlistMenu);

            mainMenu.run();
        }
    }
}
