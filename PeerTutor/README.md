# PeerTutor — Campus Skill Exchange

A terminal-based Java application for peer tutoring, with SQLite persistence through JDBC. The terminal menu and booking workflow are retained.

## Requirements
- JDK 17 or newer
- SQLite JDBC JAR in `lib/` (manual, Maven-free setup is supported)
- SLF4J API JAR in `lib/`

## Run
Open a terminal in the `PeerTutor` project folder:

Place `sqlite-jdbc-3.47.1.0.jar` and `slf4j-api-1.7.36.jar` in `lib/`, then run from the `PeerTutor` folder:

```powershell
javac -cp "lib/*" -d out src/Main.java src/model/*.java src/service/*.java
java -cp "out;lib/*" Main
```

On first run, PeerTutor creates `peertutor.db` in the project root and inserts three sample students if the database is empty. All subsequent registrations, skills, ratings, Karma balances, sessions, and group memberships are saved in that database.

## Database design
- `users`: student profile and Karma balance
- `user_skills`: skills offered by each student
- `user_ratings`: tutor ratings
- `sessions`: scheduled/completed tutoring sessions
- `session_learners`: learners participating in each group session

The application uses JDBC `Connection`, `DriverManager`, `PreparedStatement`, `Statement`, and `ResultSet`. Writes are committed in a transaction.

## Existing features
- Register students and search tutors by skill/rating.
- Register weekly tutor availability using entries such as `MONDAY 17:00-19:00; WEDNESDAY 16:00-18:00` (24-hour time).
- Show the tutor's free one-hour slots for the selected date before booking.
- Reject bookings outside the tutor's availability and prevent tutor/student time conflicts.
- Book sessions with subject, date (`yyyy-MM-dd`) and a displayed start time (`HH:mm`).
- Reject tutor time conflicts and learner double-booking.
- Join an existing same-subject group session.
- Complete sessions, transfer Karma, and rate tutors.

## GitHub / commits
The local database is deliberately excluded by `.gitignore` because it contains user-entered data. Commit source, schema, `pom.xml`, and documentation—not `peertutor.db`. A fresh clone creates its own database automatically.

```bash
git init
git add .
git commit -m "Add JDBC SQLite persistence"
```

If the repository already exists, skip `git init` and use `git add .` followed by a meaningful commit message.
