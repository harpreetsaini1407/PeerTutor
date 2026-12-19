package server;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import model.TutoringSession;
import model.User;
import service.PeerTutorService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

/** Small same-origin HTTP adapter for the existing PeerTutor JDBC service. */
public class PeerTutorServer {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final PeerTutorService SERVICE = new PeerTutorService();
    private static final service.AssignmentService ASSIGNMENTS = new service.AssignmentService();
    private static final Object LOCK = new Object();
    private static final Path WEB_ROOT = Path.of("web").toAbsolutePath().normalize();

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", PeerTutorServer::api);
        server.createContext("/", PeerTutorServer::staticFiles);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        System.out.println("PeerTutor is running at http://localhost:" + port);
        System.out.println("Press Ctrl+C to stop the server.");
    }

    private static void api(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            if ("GET".equals(method) && "/api/tutors".equals(path)) {
                String skill = query(ex).get("skill");
                synchronized (LOCK) {
                    Collection<User> users = (skill == null || skill.isBlank()) ? SERVICE.getAllUsers() : SERVICE.searchTutorsBySkill(skill);
                    List<Map<String,Object>> result = new ArrayList<>();
                    for (User u : users) result.add(userMap(u));
                    send(ex, 200, result);
                }
            } else if ("GET".equals(method) && "/api/sessions".equals(path)) {
                synchronized (LOCK) {
                    List<Map<String,Object>> result = new ArrayList<>();
                    for (TutoringSession s : SERVICE.getAllSessions()) result.add(sessionMap(s));
                    send(ex, 200, result);
                }
            } else if ("GET".equals(method) && "/api/assignments".equals(path)) {
                Map<String,String> q = query(ex);
                send(ex, 200, ASSIGNMENTS.listFor(q.get("userId"), q.get("role")));
            } else if ("GET".equals(method) && "/api/slots".equals(path)) {
                Map<String,String> q = query(ex);
                synchronized (LOCK) {
                    send(ex, 200, SERVICE.getAvailableSlots(q.get("tutorId"), q.get("date"), q.get("skill")));
                }
            } else if ("POST".equals(method)) {
                Map<String,Object> body = JSON.readValue(ex.getRequestBody(), new TypeReference<>() {});
                synchronized (LOCK) {
                    switch (path) {
                        case "/api/register" -> {
                            List<String> skills = body.get("skills") instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
                            String result = SERVICE.registerStudent(str(body,"studentId"), str(body,"name"), str(body,"department"), str(body,"availability"), skills);
                            send(ex, result.startsWith("Error:") ? 400 : 200, Map.of("message", result));
                        }
                        case "/api/book" -> {
                            String learner = str(body,"learnerId"), tutor = str(body,"tutorId"), skill = str(body,"skill");
                            String date = str(body,"date"), time = str(body,"time");
                            TutoringSession match = SERVICE.findMatchingSession(tutor, skill, date, time);
                            if (match != null && Boolean.TRUE.equals(body.get("joinExisting"))) {
                                String result = SERVICE.joinSession(match.getSessionId(), learner);
                                send(ex, result.startsWith("Error:") ? 400 : 200, Map.of("message", result));
                            } else {
                                String result = SERVICE.bookSession(learner, tutor, skill, date, time);
                                send(ex, result.startsWith("Error:") || result.startsWith("A matching") ? 400 : 200, Map.of("message", result, "matchingSessionId", match == null ? "" : match.getSessionId()));
                            }
                        }
                        case "/api/join" -> {
                            String result = SERVICE.joinSession(str(body,"sessionId"), str(body,"learnerId"));
                            send(ex, result.startsWith("Error:") ? 400 : 200, Map.of("message", result));
                        }
                        case "/api/assignments/create" -> send(ex, 200, ASSIGNMENTS.create(str(body,"sessionId"),str(body,"tutorId"),str(body,"title"),str(body,"instructions"),str(body,"notes"),str(body,"dueDate")));
                        case "/api/assignments/submit" -> send(ex, 200, ASSIGNMENTS.submit(Long.parseLong(str(body,"assignmentId")),str(body,"studentId"),str(body,"answer")));
                        case "/api/assignments/review" -> send(ex, 200, ASSIGNMENTS.review(Long.parseLong(str(body,"submissionId")),str(body,"tutorId"),Double.parseDouble(str(body,"marks")),str(body,"feedback"),str(body,"strengths"),str(body,"weakPoints")));
                        case "/api/complete" -> {
                            double rating = Double.parseDouble(str(body,"rating"));
                            String result = SERVICE.completeAndRateSession(str(body,"sessionId"), rating);
                            send(ex, result.startsWith("Error:") ? 400 : 200, Map.of("message", result));
                        }
                        default -> send(ex, 404, Map.of("message", "API endpoint not found."));
                    }
                }
            } else {
                ex.getResponseHeaders().set("Allow", "GET, POST");
                send(ex, 405, Map.of("message", "Method not allowed."));
            }
        } catch (Exception e) {
            send(ex, 400, Map.of("message", e.getMessage() == null ? "Invalid request." : e.getMessage()));
        }
    }

    private static String str(Map<String,Object> body, String key) { Object v = body.get(key); return v == null ? "" : String.valueOf(v).trim(); }
    private static Map<String,String> query(HttpExchange ex) {
        Map<String,String> map = new HashMap<>(); String raw = ex.getRequestURI().getRawQuery();
        if (raw != null) for (String pair : raw.split("&")) { String[] p = pair.split("=",2); map.put(URLDecoder.decode(p[0], StandardCharsets.UTF_8), p.length > 1 ? URLDecoder.decode(p[1], StandardCharsets.UTF_8) : ""); }
        return map;
    }
    private static Map<String,Object> userMap(User u) {
        Map<String,Object> m = new LinkedHashMap<>(); m.put("studentId",u.getStudentId()); m.put("name",u.getName()); m.put("department",u.getDepartment()); m.put("availability",u.getAvailability()); m.put("karma",u.getKarmaBalance()); m.put("rating",u.getAverageRating()); m.put("skills",u.getSkillsOffered()); return m;
    }
    private static Map<String,Object> sessionMap(TutoringSession s) {
        Map<String,Object> m = new LinkedHashMap<>(); m.put("sessionId",s.getSessionId()); m.put("learnerIds",s.getLearnerIds()); m.put("tutorId",s.getTutorId()); m.put("skill",s.getSkill()); m.put("date",s.getSessionDate()); m.put("time",s.getSessionTime()); m.put("status",s.getStatus().name()); m.put("rating",s.getRatingGiven()); return m;
    }
    private static void send(HttpExchange ex, int status, Object data) throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(data); ex.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control","no-store"); ex.sendResponseHeaders(status, bytes.length); ex.getResponseBody().write(bytes); ex.close();
    }
    private static void staticFiles(HttpExchange ex) throws IOException {
        String requested = ex.getRequestURI().getPath(); if (requested.equals("/")) requested = "/index.html";
        Path file = WEB_ROOT.resolve(requested.substring(1)).normalize();
        if (!file.startsWith(WEB_ROOT) || !Files.isRegularFile(file)) { byte[] b = "Not found".getBytes(StandardCharsets.UTF_8); ex.sendResponseHeaders(404,b.length); ex.getResponseBody().write(b); ex.close(); return; }
        String type = Files.probeContentType(file); if (type == null) type = "application/octet-stream";
        if (file.toString().endsWith(".css")) type = "text/css; charset=utf-8";
        if (file.toString().endsWith(".js")) type = "text/javascript; charset=utf-8";
        byte[] bytes = Files.readAllBytes(file); ex.getResponseHeaders().set("Content-Type",type); ex.sendResponseHeaders(200,bytes.length); ex.getResponseBody().write(bytes); ex.close();
    }
}
