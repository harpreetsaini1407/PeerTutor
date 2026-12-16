package model;

import java.io.Serializable;
import java.util.*;

public class User implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String studentId;
    private String name;
    private String department;
    private String availability; // NEW FIELD
    private int karmaBalance;
    private Set<String> skillsOffered;
    private List<Double> ratings;

    public User(String studentId, String name, String department, String availability) {
        this.studentId = studentId.trim().toUpperCase();
        this.name = name.trim();
        this.department = department.trim();
        this.availability = (availability == null || availability.trim().isEmpty()) 
                ? "Flexible" : availability.trim();
        this.karmaBalance = 50;
        this.skillsOffered = new HashSet<>();
        this.ratings = new ArrayList<>();
    }

    public void addSkill(String skill) {
        if (skill != null && !skill.trim().isEmpty()) {
            skillsOffered.add(skill.trim().toLowerCase());
        }
    }

    public void creditKarma(int amount) { this.karmaBalance += amount; }

    public boolean debitKarma(int amount) {
        if (this.karmaBalance >= amount) {
            this.karmaBalance -= amount;
            return true;
        }
        return false;
    }

    public void addRating(double stars) {
        if (stars >= 1.0 && stars <= 5.0) ratings.add(stars);
    }

    public double getAverageRating() {
        return ratings.stream().mapToDouble(Double::doubleValue).average().orElse(5.0);
    }

    public String getStudentId() { return studentId; }
    public String getName() { return name; }
    public String getDepartment() { return department; }
    public String getAvailability() { return availability; } // NEW GETTER
    public int getKarmaBalance() { return karmaBalance; }
    public Set<String> getSkillsOffered() { return skillsOffered; }
    public List<Double> getRatings() { return new ArrayList<>(ratings); }

    @Override
    public String toString() {
        return String.format("[%s] %s (%s) | Free: %s | Karma: %d | Rating: %.1f★ | Teaches: %s",
                studentId, name, department, availability, karmaBalance, getAverageRating(), skillsOffered);
    }
}