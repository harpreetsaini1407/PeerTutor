package service;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** JDBC persistence and role checks for session assignments and learner feedback. */
public class AssignmentService {
    public AssignmentService() {
        try (Connection c = DatabaseManager.getConnection(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS assignments (
                assignment_id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id TEXT NOT NULL,
                tutor_id TEXT NOT NULL,
                title TEXT NOT NULL,
                instructions TEXT NOT NULL,
                notes TEXT NOT NULL DEFAULT '',
                due_date TEXT NOT NULL,
                created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY(session_id) REFERENCES sessions(session_id) ON DELETE CASCADE,
                FOREIGN KEY(tutor_id) REFERENCES users(student_id))""");
            s.execute("""
                CREATE TABLE IF NOT EXISTS assignment_submissions (
                submission_id INTEGER PRIMARY KEY AUTOINCREMENT,
                assignment_id INTEGER NOT NULL,
                student_id TEXT NOT NULL,
                answer TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'SUBMITTED',
                marks REAL,
                feedback TEXT NOT NULL DEFAULT '',
                strengths TEXT NOT NULL DEFAULT '',
                weak_points TEXT NOT NULL DEFAULT '',
                reviewed_at TEXT,
                submitted_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                UNIQUE(assignment_id, student_id),
                FOREIGN KEY(assignment_id) REFERENCES assignments(assignment_id) ON DELETE CASCADE,
                FOREIGN KEY(student_id) REFERENCES users(student_id))""");
        } catch (SQLException e) { throw new IllegalStateException("Could not initialize assignment tables: " + e.getMessage(), e); }
    }

    public Map<String,Object> create(String sessionId, String tutorId, String title, String instructions, String notes, String dueDate) throws SQLException {
        if (blank(sessionId)||blank(tutorId)||blank(title)||blank(instructions)||blank(dueDate)) throw new IllegalArgumentException("Session, tutor, title, instructions and deadline are required.");
        try { if (LocalDate.parse(dueDate).isBefore(LocalDate.now())) throw new IllegalArgumentException("Deadline cannot be in the past."); }
        catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("Use YYYY-MM-DD for the deadline."); }
        try (Connection c=DatabaseManager.getConnection()) {
            try (PreparedStatement p=c.prepareStatement("SELECT tutor_id FROM sessions WHERE session_id=?")) {
                p.setString(1,sessionId.trim()); try(ResultSet r=p.executeQuery()) {
                    if(!r.next()) throw new IllegalArgumentException("Session ID not found.");
                    if(!r.getString(1).equalsIgnoreCase(tutorId.trim())) throw new IllegalArgumentException("Only the tutor assigned to this session can create its assignment.");
                }
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO assignments(session_id,tutor_id,title,instructions,notes,due_date) VALUES(?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)) {
                p.setString(1,sessionId.trim());p.setString(2,tutorId.trim().toUpperCase());p.setString(3,title.trim());p.setString(4,instructions.trim());p.setString(5,notes==null?"":notes.trim());p.setString(6,dueDate);
                p.executeUpdate(); try(ResultSet r=p.getGeneratedKeys()){if(r.next()) return Map.of("message","Assignment created successfully.","assignmentId",r.getLong(1));}
            }
        }
        throw new SQLException("Could not create assignment.");
    }

    public Map<String,Object> submit(long assignmentId,String studentId,String answer) throws SQLException {
        if(blank(studentId)||blank(answer)) throw new IllegalArgumentException("Student ID and answer are required.");
        try(Connection c=DatabaseManager.getConnection()) {
            String sessionId;
            try(PreparedStatement p=c.prepareStatement("SELECT session_id FROM assignments WHERE assignment_id=?")){p.setLong(1,assignmentId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("Assignment not found.");sessionId=r.getString(1);}}
            try(PreparedStatement p=c.prepareStatement("SELECT 1 FROM session_learners WHERE session_id=? AND learner_id=?")){p.setString(1,sessionId);p.setString(2,studentId.trim().toUpperCase());try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("Only students booked in this session can submit this assignment.");}}
            try(PreparedStatement p=c.prepareStatement("INSERT INTO assignment_submissions(assignment_id,student_id,answer) VALUES(?,?,?) ON CONFLICT(assignment_id,student_id) DO UPDATE SET answer=excluded.answer,status='SUBMITTED',marks=NULL,feedback='',strengths='',weak_points='',reviewed_at=NULL,submitted_at=CURRENT_TIMESTAMP")){p.setLong(1,assignmentId);p.setString(2,studentId.trim().toUpperCase());p.setString(3,answer.trim());p.executeUpdate();}
        }
        return Map.of("message","Your answer has been submitted to the tutor.");
    }

    public Map<String,Object> review(long submissionId,String tutorId,double marks,String feedback,String strengths,String weakPoints) throws SQLException {
        if(blank(tutorId)||marks<0||marks>100) throw new IllegalArgumentException("Enter a valid tutor ID and marks between 0 and 100.");
        try(Connection c=DatabaseManager.getConnection();PreparedStatement p=c.prepareStatement("UPDATE assignment_submissions SET status='REVIEWED',marks=?,feedback=?,strengths=?,weak_points=?,reviewed_at=CURRENT_TIMESTAMP WHERE submission_id=? AND assignment_id IN (SELECT assignment_id FROM assignments WHERE tutor_id=?)")) {
            p.setDouble(1,marks);p.setString(2,feedback==null?"":feedback.trim());p.setString(3,strengths==null?"":strengths.trim());p.setString(4,weakPoints==null?"":weakPoints.trim());p.setLong(5,submissionId);p.setString(6,tutorId.trim().toUpperCase());
            if(p.executeUpdate()==0)throw new IllegalArgumentException("Submission not found, or you are not its tutor.");
        }
        return Map.of("message","Review saved. Student can now see their performance report.");
    }

    public List<Map<String,Object>> listFor(String userId,String role) throws SQLException {
        if(blank(userId)) throw new IllegalArgumentException("Enter your student ID.");
        String id=userId.trim().toUpperCase(); boolean tutor="tutor".equalsIgnoreCase(role);
        List<Map<String,Object>> out=new ArrayList<>();
        String sql=tutor ? "SELECT a.*,s.student_id,s.submission_id,s.answer,s.status AS submission_status,s.marks,s.feedback,s.strengths,s.weak_points,s.submitted_at FROM assignments a LEFT JOIN assignment_submissions s ON s.assignment_id=a.assignment_id WHERE a.tutor_id=? ORDER BY a.created_at DESC,s.student_id" : "SELECT a.*,s.student_id,s.submission_id,s.answer,s.status AS submission_status,s.marks,s.feedback,s.strengths,s.weak_points,s.submitted_at FROM assignments a JOIN session_learners l ON l.session_id=a.session_id LEFT JOIN assignment_submissions s ON s.assignment_id=a.assignment_id AND s.student_id=l.learner_id WHERE l.learner_id=? ORDER BY a.created_at DESC";
        try(Connection c=DatabaseManager.getConnection();PreparedStatement p=c.prepareStatement(sql)) {
            p.setString(1,id);try(ResultSet r=p.executeQuery()) {while(r.next()) {
                Map<String,Object> m=new LinkedHashMap<>();m.put("assignmentId",r.getLong("assignment_id"));m.put("sessionId",r.getString("session_id"));m.put("tutorId",r.getString("tutor_id"));m.put("title",r.getString("title"));m.put("instructions",r.getString("instructions"));m.put("notes",r.getString("notes"));m.put("dueDate",r.getString("due_date"));m.put("studentId",r.getString("student_id"));m.put("submissionId",(Object)r.getObject("submission_id"));m.put("answer",r.getString("answer"));m.put("submissionStatus",r.getString("submission_status"));m.put("marks",(Object)r.getObject("marks"));m.put("feedback",r.getString("feedback"));m.put("strengths",r.getString("strengths"));m.put("weakPoints",r.getString("weak_points"));m.put("submittedAt",r.getString("submitted_at"));out.add(m);
            }}
        }
        return out;
    }
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
}
