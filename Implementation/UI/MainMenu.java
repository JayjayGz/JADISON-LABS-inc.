package Implementation.UI;

import java.util.Scanner;

public class MainMenu {
    private final Scanner sc;
    private final ClinicMenu clinicMenu;
    private final ProfessionalMenu professionalMenu;
    private final PatientMenu patientMenu;

    public MainMenu(Scanner sc, ClinicMenu clinicMenu, ProfessionalMenu professionalMenu, PatientMenu patientMenu) {
        this.sc = sc;
        this.clinicMenu = clinicMenu;
        this.professionalMenu = professionalMenu;
        this.patientMenu = patientMenu;
    }

    public void run() {
        while (true) {
            System.out.println("""
                    
                    Main menu
                    1. Clinic management
                    2. Professional management
                    3. Patient management
                    0. Exit
                    """);

            System.out.print("Choose an option: ");

            switch (sc.nextLine().trim()) {
                case "1" -> clinicMenu.run();
                case "2" -> professionalMenu.run();
                case "3" -> patientMenu.run();
                case "0" -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }
}