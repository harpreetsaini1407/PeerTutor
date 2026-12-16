import model.TutoringSession;
import model.User;
import service.PeerTutorService;

import java.util.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

public class Main {
    private static final PeerTutorService service = new PeerTutorService();
    private static final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {
        while (true) {
            printMenu();
            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    handleViewAllTutors();
                    break;
                case "2":
                    handleSearchBySkill();
                    break;
                case "3":
                    handleRegisterStudent();
                    break;
                case "4":
                    handleBookSession();
                    break;
                case "5":
                    handleCompleteSession();
                    break;
                case "6":
                    handleViewSessions();
                    break;
                case "0":
                    System.out.println("\nExiting PeerTutor. All data saved. Goodbye!");
                    return;
                default:
                    System.out.println("\n[!] Invalid option. Please enter a number from 0 to 6.");
            }
        }
    }

    private static void printMenu() {
        System.out.println("\n==================================================");
        System.out.println("       PEERTUTOR - CAMPUS SKILL EXCHANGE");
        System.out.println("==================================================");
        System.out.println("  1. View All Registered Tutors");
        System.out.println("  2. Search Tutors by Skill");
        System.out.println("  3. Register New Student (+50 Karma Bonus)");
        System.out.println("  4. Book a Tutoring Session (Cost: 10 Karma)");
        System.out.println("  5. Complete Session & Rate Tutor");
        System.out.println("  6. View Session History & Karma Logs");
        System.out.println("  0. Exit");
        System.out.println("==================================================");
        System.out.print("Enter your choice: ");
    }

    private static void handleViewAllTutors() {
        System.out.println("\n--- All Registered Campus Tutors ---");
        Collection<User> users = service.getAllUsers();
        if (users.isEmpty()) {
            System.out.println("No students registered yet.");
        } else {
            for (User u : users) {
                System.out.println(u);
            }
        }
    }

    private static void handleSearchBySkill() {
        System.out.print("\nEnter skill to search (e.g., java, python, dsa): ");
        String skill = scanner.nextLine();
        List<User> results = service.searchTutorsBySkill(skill);

        System.out.println("\n--- Tutors for '" + skill.trim().toUpperCase() + "' (Sorted by Rating) ---");
        if (results.isEmpty()) {
            System.out.println("No tutors found for this skill.");
        } else {
            for (User u : results) {
                System.out.println(u);
            }
        }
    }

    private static void handleRegisterStudent() {
        System.out.println("\n--- Register New Student ---");
        System.out.print("Student ID (e.g., S104): ");
        String id = scanner.nextLine();

        System.out.print("Full Name: ");
        String name = scanner.nextLine();

        System.out.print("Department (e.g., CSE, ECE): ");
        String dept = scanner.nextLine();

        System.out.println("Enter teaching availability in this format:");
        System.out.println("MONDAY 17:00-19:00; WEDNESDAY 16:00-18:00");
        System.out.println("Use 24-hour time. Each booking is one hour.");
        System.out.print("Weekly availability: ");
        String availability = scanner.nextLine();

        System.out.print("Skills you can teach (comma-separated, e.g., java, sql): ");
        String skillsInput = scanner.nextLine();
        List<String> skills = Arrays.asList(skillsInput.split(","));

        String result = service.registerStudent(id, name, dept, availability, skills);
        System.out.println("\n>> " + result);
    }

    private static void handleBookSession() {
        System.out.println("\n--- Book a Peer Tutoring Session ---");
        System.out.print("Your Student ID: ");
        String learnerId = scanner.nextLine();

        System.out.print("Tutor's Student ID: ");
        String tutorId = scanner.nextLine();

        System.out.print("Subject you want to learn: ");
        String skill = scanner.nextLine();

        System.out.print("Session date (yyyy-MM-dd, e.g., 2026-12-21): ");
        String date = scanner.nextLine().trim();
        try { date = LocalDate.parse(date).toString(); }
        catch (DateTimeParseException e) {
            System.out.println("\n[!] Invalid date. Use yyyy-MM-dd format.");
            return;
        }
        List<String> availableSlots = service.getAvailableSlots(tutorId, date, skill);
        System.out.println("\nAvailable one-hour slots (including joinable group sessions) on " + date + ":");
        if (availableSlots.isEmpty()) {
            System.out.println("No free slots are available on this date. Choose another date.");
            return;
        }
        for (String slot : availableSlots) System.out.println(" - " + slot);
        System.out.print("Choose a start time from the list (HH:mm): ");
        String time = scanner.nextLine().trim();

        try {
            date = LocalDate.parse(date).toString();
            time = LocalTime.parse(time).withSecond(0).withNano(0).toString();
        } catch (DateTimeParseException e) {
            System.out.println("\n[!] Invalid date or time. Use yyyy-MM-dd and 24-hour HH:mm format.");
            return;
        }

        TutoringSession matching = service.findMatchingSession(tutorId, skill, date, time);
        if (matching != null) {
            System.out.println("\nA tutor is already teaching " + skill.toUpperCase()
                    + " in session " + matching.getSessionId() + " at that time.");
            System.out.print("Would you like to join this group session? (yes/no): ");
            String answer = scanner.nextLine().trim();
            if (answer.equalsIgnoreCase("yes") || answer.equalsIgnoreCase("y")) {
                System.out.println("\n>> " + service.joinSession(matching.getSessionId(), learnerId));
            } else {
                System.out.println("No changes made. Please choose another date or time.");
            }
            return;
        }

        String result = service.bookSession(learnerId, tutorId, skill, date, time);
        System.out.println("\n>> " + result);
    }

    private static void handleCompleteSession() {
        System.out.println("\n--- Complete Session & Transfer Karma ---");
        System.out.print("Enter Session ID (e.g., SES-1001): ");
        String sessionId = scanner.nextLine();

        System.out.print("Rate the tutor (1.0 to 5.0): ");
        try {
            double rating = Double.parseDouble(scanner.nextLine().trim());
            if (rating < 1.0 || rating > 5.0) {
                System.out.println("\n[!] Rating must be between 1.0 and 5.0.");
                return;
            }
            String result = service.completeAndRateSession(sessionId, rating);
            System.out.println("\n>> " + result);
        } catch (NumberFormatException e) {
            System.out.println("\n[!] Invalid number entered for rating.");
        }
    }

    private static void handleViewSessions() {
        System.out.println("\n--- Tutoring Session History ---");
        List<TutoringSession> sessions = service.getAllSessions();
        if (sessions.isEmpty()) {
            System.out.println("No sessions booked yet.");
        } else {
            for (TutoringSession s : sessions) {
                System.out.println(s);
            }
        }
    }
}