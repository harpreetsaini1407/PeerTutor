# JDBC libraries (Maven-free setup)

Download these JAR files and place them in this folder:

- SQLite JDBC: https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.47.1.0/sqlite-jdbc-3.47.1.0.jar
- SLF4J API: https://repo1.maven.org/maven2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar

Then compile and run from the `PeerTutor` project folder:

```powershell
javac -cp "lib/*" -d out src/Main.java src/model/*.java src/service/*.java
java -cp "out;lib/*" Main
```
