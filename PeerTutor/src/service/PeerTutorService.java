package service;

import model.TutoringSession;
import model.User;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Locale;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

public class PeerTutorService {
    private Map<String, User> userRegistry = new HashMap<>();
    private Map<String, List<User>> skillDirectory = new HashMap<>();
    private List<TutoringSession> sessionLogs = new ArrayList<>();

    private static final int KARMA_PER_SESSION = 10;

    public PeerTutorService() {
        try {
            DatabaseManager.initialize();
            loadFromDatabase();
            if (userRegistry.isEmpty()) seedSampleData();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize PeerTutor database: " + e.getMessage(), e);
        }
    }

    private void seedSampleData() {
        registerStudent("S101", "Aarav Sharma", "CSE", "MONDAY 17:00-19:00; TUESDAY 17:00-19:00; WEDNESDAY 17:00-19:00; THURSDAY 17:00-19:00; FRIDAY 17:00-19:00", Arrays.asList("java", "dsa", "sql"));
        registerStudent("S102", "Priya Verma", "ECE", "SATURDAY 10:00-14:00; SUNDAY 10:00-14:00", Arrays.asList("python", "matlab", "circuits"));
        registerStudent("S103", "Rohan Mehta", "IT", "TUESDAY 16:00-18:00; THURSDAY 16:00-18:00", Arrays.asList("java", "web dev", "react"));
    }

    public String registerStudent(String id, String name, String dept, String availability, List<String> skills) {
        if (id == null || id.trim().isEmpty() || name == null || name.trim().isEmpty()
                || dept == null || dept.trim().isEmpty()) return "Error: Student ID, name and department are required.";
        String cleanId = id.trim().toUpperCase();
        if (userRegistry.containsKey(cleanId)) return "Error: Student ID " + cleanId + " already exists.";

        User user = new User(cleanId, name, dept, availability);
        for (String skill : skills) {
            if (skill != null && !skill.trim().isEmpty()) user.addSkill(skill.trim().toLowerCase());
        }
        userRegistry.put(cleanId, user);
        rebuildSkillDirectory();
        if (!saveToDatabase()) {
            userRegistry.remove(cleanId);
            rebuildSkillDirectory();
            return "Error: Could not save student to the database.";
        }
        return "Success: Registered " + user.getName() + " (Free: " + user.getAvailability() + ") with 50 Karma.";
    }

    public List<User> searchTutorsBySkill(String skill) {
        if (skill == null || skill.trim().isEmpty()) return Collections.emptyList();
        return skillDirectory.getOrDefault(skill.trim().toLowerCase(), Collections.emptyList()).stream()
                .sorted(Comparator.comparingDouble(User::getAverageRating).reversed()).collect(Collectors.toList());
    }

    public String bookSession(String learnerId, String tutorId, String skill) {
        return bookSession(learnerId, tutorId, skill, LocalDate.now().toString(),
                LocalTime.now().withSecond(0).withNano(0).toString());
    }

    /** Returns one-hour, currently free slots for a tutor on the requested date. */
    public List<String> getAvailableSlots(String tutorId, String date) {
        return getAvailableSlots(tutorId, date, null);
    }

    /** Also includes an existing same-subject group slot so the learner can join it. */
    public List<String> getAvailableSlots(String tutorId, String date, String skill) {
        User tutor = tutorId == null ? null : userRegistry.get(tutorId.trim().toUpperCase());
        if (tutor == null || date == null) return Collections.emptyList();
        final LocalDate requestedDate;
        try { requestedDate = LocalDate.parse(date.trim()); }
        catch (DateTimeParseException e) { return Collections.emptyList(); }

        List<TimeWindow> windows = parseAvailability(tutor.getAvailability(), requestedDate.getDayOfWeek());
        List<String> slots = new ArrayList<>();
        for (TimeWindow window : windows) {
            for (LocalTime start = window.start; !start.plusHours(1).isAfter(window.end); start = start.plusHours(1)) {
                LocalTime end = start.plusHours(1);
                boolean busy = false;
                boolean joinableGroupSlot = false;
                for (TutoringSession session : sessionLogs) {
                    if (session.getStatus() != TutoringSession.Status.SCHEDULED
                            || !session.getTutorId().equalsIgnoreCase(tutor.getStudentId())
                            || !requestedDate.toString().equals(session.getSessionDate())) continue;
                    LocalTime bookedStart = LocalTime.parse(session.getSessionTime());
                    LocalTime bookedEnd = bookedStart.plusHours(1);
                    if (start.isBefore(bookedEnd) && bookedStart.isBefore(end)) {
                        if (skill != null && session.getSkill().equalsIgnoreCase(skill.trim())) joinableGroupSlot = true;
                        else busy = true;
                    }
                }
                if ((!busy || joinableGroupSlot) && !slots.contains(start.toString())) slots.add(start.toString());
            }
        }
        Collections.sort(slots);
        return slots;
    }

    private static class TimeWindow {
        final LocalTime start, end;
        TimeWindow(LocalTime start, LocalTime end) { this.start = start; this.end = end; }
    }

    /** Availability format: MONDAY 17:00-19:00; WEDNESDAY 16:00-18:00. */
    private List<TimeWindow> parseAvailability(String availability, DayOfWeek day) {
        List<TimeWindow> result = new ArrayList<>();
        if (availability == null) return result;
        String[] entries = availability.split(";");
        for (String entry : entries) {
            String[] parts = entry.trim().split("\\s+", 2);
            if (parts.length != 2 || !dayMatches(parts[0], day)) continue;
            String[] range = parts[1].split("-");
            if (range.length != 2) continue;
            try {
                LocalTime start = LocalTime.parse(range[0].trim());
                LocalTime end = LocalTime.parse(range[1].trim());
                if (start.isBefore(end)) result.add(new TimeWindow(start, end));
            } catch (DateTimeParseException ignored) { }
        }
        // Backward compatibility for the sample availability strings in older databases.
        if (result.isEmpty()) {
            String legacy = availability.toLowerCase(Locale.ROOT).replace(" ", "");
            String range = null;
            if (legacy.contains("mon-fri") && day.getValue() <= 5) range = "17:00-19:00";
            else if (legacy.contains("weekends") && day.getValue() >= 6) range = "10:00-14:00";
            else if (legacy.contains("tue&thu") && (day == DayOfWeek.TUESDAY || day == DayOfWeek.THURSDAY)) range = "16:00-18:00";
            if (range != null) {
                String[] r = range.split("-");
                result.add(new TimeWindow(LocalTime.parse(r[0]), LocalTime.parse(r[1])));
            }
        }
        return result;
    }

    private boolean dayMatches(String token, DayOfWeek day) {
        String value = token.toUpperCase(Locale.ROOT);
        return value.equals(day.name()) || value.equals(day.name().substring(0, 3));
    }

    public TutoringSession findMatchingSession(String tutorId, String skill, String date, String time) {
        if (tutorId == null || skill == null || date == null || time == null) return null;
        String cleanTutor = tutorId.trim().toUpperCase();
        String cleanSkill = skill.trim().toLowerCase();
        String cleanTime = normalizeTime(time);
        for (TutoringSession session : sessionLogs) {
            if (session.getStatus() == TutoringSession.Status.SCHEDULED
                    && session.getTutorId().equalsIgnoreCase(cleanTutor)
                    && cleanSkill.equalsIgnoreCase(session.getSkill())
                    && date.equals(session.getSessionDate()) && cleanTime.equals(session.getSessionTime())) return session;
        }
        return null;
    }

    public String bookSession(String learnerId, String tutorId, String skill, String date, String time) {
        User learner = learnerId == null ? null : userRegistry.get(learnerId.trim().toUpperCase());
        User tutor = tutorId == null ? null : userRegistry.get(tutorId.trim().toUpperCase());
        if (learner == null || tutor == null) return "Error: Invalid Learner or Tutor ID.";
        if (learner.getStudentId().equals(tutor.getStudentId())) return "Error: Cannot book yourself.";
        if (skill == null || skill.trim().isEmpty()) return "Error: Subject is required.";
        String cleanSkill = skill.trim().toLowerCase();
        if (!tutor.getSkillsOffered().contains(cleanSkill)) return "Error: Tutor does not teach " + skill + ".";
        if (learner.getKarmaBalance() < KARMA_PER_SESSION) return "Error: Insufficient Karma (Need 10 pts). Teach a skill to earn more!";

        final String cleanDate;
        final String cleanTime;
        try {
            cleanDate = LocalDate.parse(date.trim()).toString();
            cleanTime = LocalTime.parse(time.trim()).withSecond(0).withNano(0).toString();
        } catch (DateTimeParseException | NullPointerException e) {
            return "Error: Invalid date or time. Use yyyy-MM-dd and 24-hour HH:mm format.";
        }

        if (!getAvailableSlots(tutor.getStudentId(), cleanDate, cleanSkill).contains(cleanTime)) {
            return "Error: " + tutor.getName() + " is not available at " + cleanTime
                    + " on " + cleanDate + ". Choose one of the displayed available one-hour slots.";
        }

        LocalTime requestedStart = LocalTime.parse(cleanTime);
        LocalTime requestedEnd = requestedStart.plusHours(1);
        for (TutoringSession session : sessionLogs) {
            if (session.getStatus() != TutoringSession.Status.SCHEDULED
                    || !cleanDate.equals(session.getSessionDate())) continue;
            LocalTime existingStart = LocalTime.parse(session.getSessionTime());
            LocalTime existingEnd = existingStart.plusHours(1);
            boolean overlaps = requestedStart.isBefore(existingEnd) && existingStart.isBefore(requestedEnd);
            if (!overlaps) continue;
            if (session.getTutorId().equalsIgnoreCase(tutor.getStudentId())) {
                if (session.getSkill().equalsIgnoreCase(cleanSkill)
                        && cleanTime.equals(session.getSessionTime()))
                    return "A matching group session already exists. Ask to join session " + session.getSessionId() + ".";
                return "Tutor is busy teaching " + session.getSkill().toUpperCase() + " at that time. Please choose another slot.";
            }
            if (session.hasLearner(learner.getStudentId()))
                return "You already have a session booked during that time.";
        }

        String sessionId = "SES-" + (1000 + sessionLogs.size() + 1);
        TutoringSession session = new TutoringSession(sessionId, learner.getStudentId(), tutor.getStudentId(), cleanSkill, cleanDate, cleanTime);
        sessionLogs.add(session);
        if (!saveToDatabase()) {
            sessionLogs.remove(session);
            return "Error: Could not save booking to the database.";
        }
        return "Session Booked! ID: " + sessionId + " | " + cleanDate + " at " + cleanTime + " (Complete it after tutoring to transfer Karma).";
    }

    public String joinSession(String sessionId, String learnerId) {
        User learner = learnerId == null ? null : userRegistry.get(learnerId.trim().toUpperCase());
        if (learner == null) return "Error: Invalid Learner ID.";
        if (learner.getKarmaBalance() < KARMA_PER_SESSION) return "Error: Insufficient Karma (Need 10 pts).";
        for (TutoringSession session : sessionLogs) {
            if (session.getSessionId().equalsIgnoreCase(sessionId.trim())) {
                if (session.getStatus() != TutoringSession.Status.SCHEDULED) return "Error: This session is no longer available.";
                if (session.hasLearner(learner.getStudentId())) return "You have already joined this session.";
                for (TutoringSession other : sessionLogs) {
                    if (other.getStatus() == TutoringSession.Status.SCHEDULED
                            && other.getLearnerIds().contains(learner.getStudentId())
                            && Objects.equals(session.getSessionDate(), other.getSessionDate())
                            && Objects.equals(session.getSessionTime(), other.getSessionTime()))
                        return "Error: You already have a session booked at that date and time.";
                }
                session.addLearner(learner.getStudentId());
                if (!saveToDatabase()) return "Error: Could not save group membership to the database.";
                return "Successfully joined session " + session.getSessionId() + ". Subject: " + session.getSkill().toUpperCase() + " | Tutor: " + session.getTutorId();
            }
        }
        return "Error: Session ID not found.";
    }

    public String completeAndRateSession(String sessionId, double rating) {
        if (rating < 1.0 || rating > 5.0) return "Error: Rating must be between 1.0 and 5.0.";
        for (TutoringSession session : sessionLogs) {
            if (session.getSessionId().equalsIgnoreCase(sessionId.trim())) {
                if (session.getStatus() == TutoringSession.Status.COMPLETED) return "Error: Session is already completed.";
                List<String> learnerIds = session.getLearnerIds();
                for (String id : learnerIds) {
                    User learner = userRegistry.get(id);
                    if (learner == null) return "Error: Learner record missing for " + id + ".";
                    if (learner.getKarmaBalance() < KARMA_PER_SESSION) return "Error: Learner " + id + " no longer has enough Karma.";
                }
                User tutor = userRegistry.get(session.getTutorId());
                if (tutor == null) return "Error: Tutor record not found.";
                for (String id : learnerIds) userRegistry.get(id).debitKarma(KARMA_PER_SESSION);
                tutor.creditKarma(KARMA_PER_SESSION * learnerIds.size());
                tutor.addRating(rating);
                session.markCompleted(rating);
                if (!saveToDatabase()) return "Error: Could not save completion to the database.";
                return String.format("Completed %s! %d Karma transferred to %s for %d learner(s). New Rating: %.1f★",
                        session.getSessionId(), KARMA_PER_SESSION * learnerIds.size(), tutor.getName(), learnerIds.size(), tutor.getAverageRating());
            }
        }
        return "Error: Session ID not found.";
    }

    private String normalizeTime(String time) {
        try { return LocalTime.parse(time.trim()).withSecond(0).withNano(0).toString(); }
        catch (Exception e) { return time.trim(); }
    }

    public Collection<User> getAllUsers() { return userRegistry.values(); }
    public List<TutoringSession> getAllSessions() { return sessionLogs; }

    private void rebuildSkillDirectory() {
        skillDirectory.clear();
        for (User user : userRegistry.values()) for (String skill : user.getSkillsOffered())
            skillDirectory.computeIfAbsent(skill, key -> new ArrayList<>()).add(user);
    }

    /** Loads Java objects from normalized SQLite tables using JDBC ResultSet mapping. */
    private void loadFromDatabase() throws SQLException {
        userRegistry.clear(); skillDirectory.clear(); sessionLogs.clear();
        try (Connection c = DatabaseManager.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT student_id, name, department, availability, karma_balance FROM users")) {
            while (rs.next()) {
                User user = new User(rs.getString("student_id"), rs.getString("name"), rs.getString("department"), rs.getString("availability"));
                int karma = rs.getInt("karma_balance");
                if (karma > 50) user.creditKarma(karma - 50); else if (karma < 50) user.debitKarma(50 - karma);
                userRegistry.put(user.getStudentId(), user);
            }
        }
        try (Connection c = DatabaseManager.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT student_id, skill FROM user_skills")) {
            while (rs.next()) { User user = userRegistry.get(rs.getString("student_id")); if (user != null) user.addSkill(rs.getString("skill")); }
        }
        try (Connection c = DatabaseManager.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT student_id, rating FROM user_ratings ORDER BY rating_id")) {
            while (rs.next()) { User user = userRegistry.get(rs.getString("student_id")); if (user != null) user.addRating(rs.getDouble("rating")); }
        }
        try (Connection c = DatabaseManager.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM sessions ORDER BY rowid")) {
            while (rs.next()) {
                String id = rs.getString("session_id");
                List<String> learners = getLearners(c, id);
                if (learners.isEmpty()) continue;
                TutoringSession session = new TutoringSession(id, learners.get(0), rs.getString("tutor_id"), rs.getString("skill"), rs.getString("session_date"), rs.getString("session_time"));
                for (int i = 1; i < learners.size(); i++) session.addLearner(learners.get(i));
                if ("COMPLETED".equals(rs.getString("status"))) session.markCompleted(rs.getDouble("rating_given"));
                sessionLogs.add(session);
            }
        }
        rebuildSkillDirectory();
    }

    private List<String> getLearners(Connection c, String sessionId) throws SQLException {
        List<String> ids = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT learner_id FROM session_learners WHERE session_id = ? ORDER BY rowid")) {
            ps.setString(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) ids.add(rs.getString(1)); }
        }
        return ids;
    }

    /** Persists the current application state in one JDBC transaction. */
    private boolean saveToDatabase() {
        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                st.executeUpdate("DELETE FROM session_learners");
                st.executeUpdate("DELETE FROM sessions");
                st.executeUpdate("DELETE FROM user_ratings");
                st.executeUpdate("DELETE FROM user_skills");
                st.executeUpdate("DELETE FROM users");
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO users(student_id,name,department,availability,karma_balance) VALUES(?,?,?,?,?)")) {
                for (User u : userRegistry.values()) {
                    ps.setString(1,u.getStudentId()); ps.setString(2,u.getName()); ps.setString(3,u.getDepartment());
                    ps.setString(4,u.getAvailability()); ps.setInt(5,u.getKarmaBalance()); ps.addBatch();
                }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO user_skills(student_id,skill) VALUES(?,?)")) {
                for (User u : userRegistry.values()) for (String skill : u.getSkillsOffered()) { ps.setString(1,u.getStudentId()); ps.setString(2,skill); ps.addBatch(); }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO user_ratings(student_id,rating) VALUES(?,?)")) {
                for (User u : userRegistry.values()) for (double rating : u.getRatings()) { ps.setString(1,u.getStudentId()); ps.setDouble(2,rating); ps.addBatch(); }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO sessions(session_id,tutor_id,skill,session_date,session_time,status,rating_given,created_at) VALUES(?,?,?,?,?,?,?,?)")) {
                for (TutoringSession s : sessionLogs) {
                    ps.setString(1,s.getSessionId()); ps.setString(2,s.getTutorId()); ps.setString(3,s.getSkill());
                    ps.setString(4,s.getSessionDate()); ps.setString(5,s.getSessionTime()); ps.setString(6,s.getStatus().name());
                    ps.setDouble(7,s.getRatingGiven()); ps.setString(8,s.getTimestamp()); ps.addBatch();
                }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO session_learners(session_id,learner_id) VALUES(?,?)")) {
                for (TutoringSession s : sessionLogs) for (String learner : s.getLearnerIds()) { ps.setString(1,s.getSessionId()); ps.setString(2,learner); ps.addBatch(); }
                ps.executeBatch();
            }
            c.commit();
            return true;
        } catch (SQLException e) {
            System.err.println("Database save failed: " + e.getMessage());
            return false;
        }
    }
}
