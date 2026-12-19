# PeerTutor — Campus Skill Exchange

PeerTutor is a Java 17 + SQLite peer-tutoring application with a responsive browser frontend. The original Java service and JDBC/SQLite persistence remain the source of truth. A small JDK HTTP server exposes the existing service methods to the frontend.

## Features

- Responsive dashboard with campus member, session and skill counts.
- Browse tutors and search by name, department, student ID or skill.
- Register a student with department, skills and weekly availability (50 starter Karma).
- Book a one-hour tutoring session by tutor, subject, date and an available time.
- Join an existing same-subject group session.
- View scheduled and completed sessions.
- Complete a session and rate the tutor; the existing service transfers 10 Karma per learner.
- Existing validation remains in `PeerTutorService`: tutor availability, tutor/student conflicts, group-session rules, Karma balance and database persistence.

## Requirements

- JDK 17 or newer
- Maven 3.8 or newer
- Internet access on the first Maven run to download dependencies

## Run the web application

1. Extract the project ZIP.
2. Open a terminal in the `PeerTutor` project folder (the folder containing `pom.xml`).
3. Run:

   ```bash
   mvn clean compile exec:java
   ```

4. Open **http://localhost:8080** in your browser.
5. Keep the terminal open while using the website. Press `Ctrl+C` to stop the server.

The app creates `peertutor.db` in the project folder on first run and seeds three sample student profiles when the database is empty. Use the sample IDs `S101`, `S102` and `S103` to try booking. The database is shared by the web app and terminal app.

## Run the original terminal application

The terminal menu is still available. From the project folder, run:

```bash
mvn -q compile exec:java -Dexec.mainClass=Main
```

## Availability format

Use weekday names and 24-hour time, separated by semicolons. Each booking is one hour.

```text
MONDAY 17:00-19:00; WEDNESDAY 16:00-18:00; FRIDAY 10:00-12:00
```

## Project structure

```text
PeerTutor/
├── database/schema.sql
├── src/
│   ├── Main.java                 # Original terminal interface
│   ├── model/                    # User and tutoring session models
│   ├── service/                  # Existing business logic and JDBC persistence
│   └── server/PeerTutorServer.java # HTTP API and static web server
├── web/
│   ├── index.html
│   ├── styles.css
│   └── app.js
├── pom.xml
└── README.md
```

## Database and GitHub

SQLite data is stored locally in `peertutor.db`. It is intentionally ignored by Git because it contains student-entered data. Commit source code, schema, frontend, Maven configuration and documentation—not the local database.

```bash
git add .
git commit -m "Add responsive PeerTutor web frontend"
```

## Notes

- This is a local development/demo server, intended to run on your own computer.
- Do not expose it publicly without adding authentication, authorization, HTTPS and production-grade request validation.
- The terminal interface remains in `src/Main.java`; the web frontend is served by `server.PeerTutorServer`.

## Assignment and performance tracking (added)

- A tutor can publish an assignment for a session they tutor, including a title, questions/instructions, plain-text study notes or resource links, and a due date.
- Only learners listed as booked in that session can access and submit its assignment.
- Students can update their submission until the tutor reviews it.
- The tutor can review each submission with marks out of 100, overall feedback, strengths, and weak points / topics to practise.
- Students can see the saved performance report from the Assignments & reports workspace.
- Assignment and submission data is stored in SQLite in `assignments` and `assignment_submissions` tables. Existing databases are upgraded automatically when the server starts; existing users, sessions and bookings are retained.

### Using the new workspace

1. Start the server and open `http://localhost:8080`.
2. Open **Assignments & reports** in the sidebar.
3. Tutor: choose **Tutor**, enter the tutor's student ID, load the workspace, then create an assignment using a session ID where that student is the tutor.
4. Student: choose **Student**, enter the learner's student ID, and load the workspace. Only assignments for sessions that learner joined will appear.
5. Submit the answer. The tutor loads their workspace again, reviews the submission and saves marks, feedback, strengths and weak points. The student reloads to see the report.

**Demo security note:** The existing application does not have account login/authentication. The assignment endpoints check that the entered ID matches the tutor or learner recorded for the session, but this is suitable only for a local classroom demo. Add proper authentication before deploying it on a public network.
