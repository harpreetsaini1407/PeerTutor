package model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class TutoringSession implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Status { SCHEDULED, COMPLETED }

    private String sessionId;
    // Kept for compatibility with the original serialized project.
    private String learnerId;
    private String tutorId;
    private String skill;
    private Status status;
    private double ratingGiven;
    private String timestamp;

    // New fields. Old serialized sessions will receive null values for these fields.
    private String sessionDate;
    private String sessionTime;
    private List<String> learnerIds;

    public TutoringSession(String sessionId, String learnerId, String tutorId, String skill) {
        this(sessionId, learnerId, tutorId, skill,
                LocalDateTime.now().toLocalDate().toString(),
                LocalDateTime.now().toLocalTime().withSecond(0).withNano(0).toString());
    }

    public TutoringSession(String sessionId, String learnerId, String tutorId, String skill,
                           String sessionDate, String sessionTime) {
        this.sessionId = sessionId;
        this.learnerId = learnerId;
        this.tutorId = tutorId;
        this.skill = skill.trim().toLowerCase();
        this.status = Status.SCHEDULED;
        this.timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm"));
        this.sessionDate = sessionDate;
        this.sessionTime = sessionTime;
        this.learnerIds = new ArrayList<>();
        this.learnerIds.add(learnerId);
    }

    private void initializeLearnersIfNeeded() {
        if (learnerIds == null) {
            learnerIds = new ArrayList<>();
            if (learnerId != null) learnerIds.add(learnerId);
        }
    }

    public boolean addLearner(String newLearnerId) {
        initializeLearnersIfNeeded();
        if (learnerIds.contains(newLearnerId)) return false;
        learnerIds.add(newLearnerId);
        return true;
    }

    public List<String> getLearnerIds() {
        initializeLearnersIfNeeded();
        return new ArrayList<>(learnerIds);
    }

    public boolean hasLearner(String id) {
        initializeLearnersIfNeeded();
        return learnerIds.contains(id);
    }

    public void markCompleted(double rating) {
        this.status = Status.COMPLETED;
        this.ratingGiven = rating;
    }

    public String getSessionId() { return sessionId; }
    public String getLearnerId() { return learnerId; }
    public String getTutorId() { return tutorId; }
    public String getSkill() { return skill; }
    public Status getStatus() { return status; }
    public String getSessionDate() { return sessionDate; }
    public String getSessionTime() { return sessionTime; }
    public double getRatingGiven() { return ratingGiven; }
    public String getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        String ratingText = (status == Status.COMPLETED) ? String.format(" | Rated: %.1f★", ratingGiven) : "";
        String scheduleText = (sessionDate == null || sessionTime == null)
                ? timestamp : sessionDate + " at " + sessionTime;
        return String.format("%s | Skill: %s | Learners: %s -> Tutor: %s | Status: %s (%s)%s",
                sessionId, skill.toUpperCase(), getLearnerIds(), tutorId, status, scheduleText, ratingText);
    }
}
