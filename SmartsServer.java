import com.sun.net.httpserver.*;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.*;

/**
 * SMARTS server.
 *
 * Run:  java SmartsServer.java          (this computer only)
 *       java SmartsServer.java lan      (let other computers connect)
 */
public class SmartsServer {

    static final String STATION_KEY = "change-this-key";
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    static final Path STUDENTS    = Path.of("students.csv");
    static final Path LOG         = Path.of("attendance.csv");
    static final Path USERS_FILE  = Path.of("users.csv");
    static final Path GUARDIANS   = Path.of("guardians.csv");
    static final Path SCHEDULE    = Path.of("schedule.csv");
    static final Path AUDIT       = Path.of("audit.csv");
    static final Path SETTINGS    = Path.of("settings.csv");
    static final Path LOCATIONS   = Path.of("locations.csv");

    static class User {
        String role, section; byte[] hash;
        User(String r, String s, byte[] h) { role = r; section = s; hash = h; }
        String role() { return role; }
        String section() { return section; }
        byte[] hash() { return hash; }
    }

    static final byte[] SALT = new SecureRandom().generateSeed(16);
    static final Map<String, User> users = new HashMap<>();
    static final Map<String, String> sessions = new HashMap<>();
    static final Map<String, String[]> students = new LinkedHashMap<>();
    static final List<String[]> logs = new ArrayList<>();
    static final List<String[]> guardians = new ArrayList<>();
    static final List<String[]> schedule = new ArrayList<>();
    static final List<String[]> audit = new ArrayList<>();
    static final Map<String, String> settings = new LinkedHashMap<>();
    static final List<String[]> locations = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        // v2.2 — always re-seed demo accounts (SALT is per-run)
        Set<String> DEMO = Set.of("labstaff", "teacher", "admin", "itadmin");
        if (Files.exists(USERS_FILE)) {
            for (String line : Files.readAllLines(USERS_FILE)) {
                String[] p = line.split(",", -1);
                if (p.length == 4 && !DEMO.contains(p[0])) {
                    users.put(p[0], new User(p[1], p[2], Base64.getDecoder().decode(p[3])));
                }
            }
        }
        users.put("labstaff", new User("Lab Staff", "", hash("lab123")));
        users.put("teacher",  new User("Teacher", "BSIT-3A", hash("teach123")));
        users.put("admin",    new User("School Admin", "", hash("admin123")));
        users.put("itadmin",  new User("IT Admin", "", hash("it123")));
        persistUsers();

        if (!Files.exists(STUDENTS)) {
            Files.write(STUDENTS, List.of(
                    "1001,Sample Student A,BSIT-3A,09000000000,yes",
                    "1002,Sample Student B,BSIT-3B,09000000000,no"));
        }
        for (String line : Files.readAllLines(STUDENTS)) {
            String[] p = line.split(",", -1);
            if (p.length == 5) students.put(p[0], p);
        }

        if (Files.exists(LOG)) {
            for (String line : Files.readAllLines(LOG)) {
                String[] p = line.split(",", -1);
                if (p.length == 6 || p.length == 7) {
                    String[] row = Arrays.copyOf(p, 7);
                    if (row[6] == null) row[6] = "";
                    logs.add(row);
                }
            }
        }

        if (!Files.exists(GUARDIANS)) Files.write(GUARDIANS, List.of("1001,Parent A,09170000001,yes"));
        if (!Files.exists(SCHEDULE)) Files.write(SCHEDULE, List.of("BSIT-3A,Networking,Mon,08:00 AM,10:00 AM,Lab 3 Networking"));
        if (!Files.exists(SETTINGS)) Files.write(SETTINGS, List.of("school_name,University of Cebu", "sms_enabled,simulated"));
        if (!Files.exists(LOCATIONS)) Files.write(LOCATIONS, List.of("Computer Lab 1", "Computer Lab 2", "Lab 3 Networking"));

        loadCsv(GUARDIANS, guardians);
        loadCsv(SCHEDULE, schedule);
        loadCsv(AUDIT, audit);
        for (String line : Files.readAllLines(SETTINGS)) {
            int i = line.indexOf(',');
            if (i > 0) settings.put(line.substring(0, i), line.substring(i + 1));
        }
        for (String line : Files.readAllLines(LOCATIONS)) {
            if (!line.isBlank()) locations.add(line.split(",", -1));
        }

        String host = args.length > 0 && args[0].equals("lan") ? "0.0.0.0" : "127.0.0.1";
        HttpServer server = HttpServer.create(new InetSocketAddress(host, 8080), 0);
        server.createContext("/", SmartsServer::handle);
        server.start();
        System.out.println("SMARTS is running. Open http://localhost:8080");
    }

    static void loadCsv(Path p, List<String[]> target) throws IOException {
        if (!Files.exists(p)) return;
        for (String line : Files.readAllLines(p)) {
            String[] parts = line.split(",", -1);
            if (parts.length >= 2) target.add(parts);
        }
    }

    static void persistUsers() throws IOException {
        List<String> out = new ArrayList<>();
        for (var e : users.entrySet()) {
            User u = e.getValue();
            out.add(e.getKey() + "," + u.role + "," + u.section + "," + Base64.getEncoder().encodeToString(u.hash));
        }
        Files.write(USERS_FILE, out);
    }

    static byte[] hash(String pass) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(pass.toCharArray(), SALT, 120_000, 256))
                .getEncoded();
    }

    static void logAudit(String user, String action) {
        String line = LocalDateTime.now().format(FMT) + "," + clean(user) + "," + clean(action);
        try { Files.writeString(AUDIT, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND); }
        catch (IOException ignored) {}
        audit.add(line.split(",", -1));
    }

    static void handle(HttpExchange x) throws IOException {
        try {
            String path = x.getRequestURI().getPath();
            boolean post = x.getRequestMethod().equals("POST");
            Map<String, String> f = post ? form(x) : Map.of();

            if (path.equals("/")) {
                send(x, 200, "text/html", Files.readString(Path.of("index.html")));
                return;
            }

            if (path.equals("/api/checkin") && post) {
                if (!STATION_KEY.equals(x.getRequestHeaders().getFirst("X-Station-Key"))) {
                    send(x, 403, "text/plain", "Station not allowed."); return;
                }
                send(x, 200, "text/plain", checkIn(clean(f.get("id")), clean(f.get("location"))));
                return;
            }

            if (path.equals("/api/login") && post) {
                String name = f.getOrDefault("user", "");
                User u = users.get(name);
                if (u == null || !MessageDigest.isEqual(u.hash, hash(f.getOrDefault("pass", "")))) {
                    send(x, 401, "text/plain", "Wrong username or password."); return;
                }
                String token = UUID.randomUUID().toString();
                sessions.put(token, name);
                x.getResponseHeaders().add("Set-Cookie", "sid=" + token + "; HttpOnly; SameSite=Strict; Path=/");
                logAudit(name, "login");
                send(x, 200, "text/plain", "OK");
                return;
            }

            if (path.equals("/api/password") && post) {
                String name = f.getOrDefault("user", "");
                String oldP = f.getOrDefault("old", "");
                String next = f.getOrDefault("next", "");
                User u = users.get(name);
                if (u == null || !MessageDigest.isEqual(u.hash, hash(oldP))) {
                    send(x, 401, "text/plain", "Current password is incorrect."); return;
                }
                if (next.length() < 6) {
                    send(x, 400, "text/plain", "New password must be at least 6 characters."); return;
                }
                users.put(name, new User(u.role, u.section, hash(next)));
                persistUsers();
                logAudit(name, "password_change");
                send(x, 200, "text/plain", "Password updated.");
                return;
            }

            String cookie = Objects.toString(x.getRequestHeaders().getFirst("Cookie"), "");
            String token = Arrays.stream(cookie.split("; "))
                    .filter(c -> c.startsWith("sid="))
                    .map(c -> c.substring(4))
                    .findFirst().orElse("");
            String name = sessions.get(token);
            if (name == null) { send(x, 401, "text/plain", "Please log in."); return; }

            User u = users.get(name);
            boolean admin = u.role.equals("School Admin");
            boolean staff = admin || u.role.equals("Teacher");

            if (path.equals("/api/logout") && post) {
                sessions.remove(token);
                logAudit(name, "logout");
                send(x, 200, "text/plain", "OK");

            } else if (path.equals("/api/students") && post) {
                if (!admin) { send(x, 403, "text/plain", "Not allowed."); return; }
                String[] st = {
                        clean(f.get("id")), clean(f.get("name")), clean(f.get("section")),
                        clean(f.get("mobile")), "yes".equals(f.get("consent")) ? "yes" : "no"
                };
                if (st[0].isEmpty() || st[1].isEmpty() || st[2].isEmpty() || !st[3].matches("09\\d{9}")) {
                    send(x, 400, "text/plain", "Fill in all fields. Mobile must be 11 digits starting with 09."); return;
                }
                if (students.containsKey(st[0])) {
                    send(x, 400, "text/plain", "That student ID already exists."); return;
                }
                Files.writeString(STUDENTS, String.join(",", st) + "\n", StandardOpenOption.APPEND);
                students.put(st[0], st);
                logAudit(name, "student_add:" + st[0]);
                send(x, 200, "text/plain", "Student saved.");

            } else if (path.equals("/api/students/update") && post) {
                if (!admin) { send(x, 403, "text/plain", "Not allowed."); return; }
                String id = clean(f.get("id"));
                String[] cur = students.get(id);
                if (cur == null) { send(x, 404, "text/plain", "Student not found."); return; }
                String[] st = {
                        id, clean(f.get("name")), clean(f.get("section")),
                        clean(f.get("mobile")), "yes".equals(f.get("consent")) ? "yes" : "no"
                };
                if (!st[3].matches("09\\d{9}")) {
                    send(x, 400, "text/plain", "Mobile must be 11 digits starting with 09."); return;
                }
                students.put(id, st);
                persistStudents();
                logAudit(name, "student_update:" + id);
                send(x, 200, "text/plain", "Student updated.");

            } else if (path.equals("/api/students/delete") && post) {
                if (!admin) { send(x, 403, "text/plain", "Not allowed."); return; }
                String id = clean(f.get("id"));
                if (students.remove(id) == null) {
                    send(x, 404, "text/plain", "Student not found."); return;
                }
                persistStudents();
                logAudit(name, "student_delete:" + id);
                send(x, 200, "text/plain", "Student deleted.");

            } else if (path.equals("/api/schedule/add") && post) {
                if (!staff) { send(x, 403, "text/plain", "Not allowed."); return; }
                String[] row = {
                        clean(f.get("section")), clean(f.get("subject")), clean(f.get("day")),
                        clean(f.get("start")), clean(f.get("end")), clean(f.get("room"))
                };
                for (String v : row) if (v.isEmpty()) {
                    send(x, 400, "text/plain", "Fill in all schedule fields."); return;
                }
                Files.writeString(SCHEDULE, String.join(",", row) + "\n", StandardOpenOption.APPEND);
                schedule.add(row);
                logAudit(name, "schedule_add");
                send(x, 200, "text/plain", "Schedule saved.");

            } else if (path.equals("/api/data")) {
                String rows = json(logs.stream().filter(r -> u.section.isEmpty() || u.section.equals(r[3])));
                String list = admin ? json(students.values().stream()) : "[]";
                String sched = json(schedule.stream());
                String guard = admin ? json(guardians.stream()) : "[]";
                String auditRows = u.role.equals("IT Admin") ? json(audit.stream()) : "[]";
                String locRows = json(locations.stream());
                String setRows = settings.entrySet().stream()
                        .map(e -> "[\"" + e.getKey() + "\",\"" + e.getValue() + "\"]")
                        .collect(Collectors.joining(",", "[", "]"));
                send(x, 200, "application/json",
                        "{\"name\":\"" + name + "\",\"role\":\"" + u.role
                        + "\",\"rows\":" + rows
                        + ",\"students\":" + list
                        + ",\"schedule\":" + sched
                        + ",\"guardians\":" + guard
                        + ",\"audit\":" + auditRows
                        + ",\"locations\":" + locRows
                        + ",\"settings\":" + setRows + "}");

            } else {
                send(x, 404, "text/plain", "Not found.");
            }

        } catch (Exception e) {
            e.printStackTrace();
            send(x, 500, "text/plain", "Server error. Nothing was confirmed.");
        }
    }

    static void persistStudents() throws IOException {
        List<String> out = new ArrayList<>();
        for (String[] s : students.values()) out.add(String.join(",", s));
        Files.write(STUDENTS, out);
    }

    static String checkIn(String id, String location) throws IOException {
        String[] s = students.get(id);
        if (s == null) return "Unknown student ID.";

        LocalDateTime now = LocalDateTime.now();
        String stamp = now.format(FMT);
        String today = stamp.substring(0, 10);

        String[] open = null;
        for (String[] r : logs) {
            if (!r[1].equals(id)) continue;
            String last = r[6].isEmpty() ? r[0] : r[6];
            if (r[4].equals(location)
                    && Duration.between(LocalDateTime.parse(last, FMT), now).getSeconds() < 60) {
                return "Already recorded. Wait one minute.";
            }
            if (r[6].isEmpty() && r[0].startsWith(today)) open = r;
        }

        if (open != null) {
            if (!open[4].equals(location)) return "Time out first at " + open[4] + ".";
            open[6] = stamp;
            persistLogs();
            return "TIME OUT recorded: " + s[1];
        }

        String smsState = s[4].equals("yes") ? "Simulated" : "No consent";
        String[] row = { stamp, id, s[1], s[2], location, smsState, "" };
        Files.writeString(LOG, String.join(",", row) + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        logs.add(row);
        return "TIME IN recorded: " + s[1];
    }

    static void persistLogs() throws IOException {
        Path temp = Path.of("attendance.tmp");
        Files.write(temp, logs.stream().map(r -> String.join(",", r)).toList());
        Files.move(temp, LOG, StandardCopyOption.REPLACE_EXISTING);
    }

    static String clean(String v) {
        return v == null ? "" : v.replaceAll("[,\\r\\n]", " ").strip().replaceFirst("^[=+\\-@]+", "");
    }

    static Map<String, String> form(HttpExchange x) throws IOException {
        Map<String, String> m = new HashMap<>();
        String body = new String(x.getRequestBody().readNBytes(8000), StandardCharsets.UTF_8);
        for (String pair : body.split("&")) {
            String[] p = pair.split("=", 2);
            if (p.length == 2) {
                m.put(URLDecoder.decode(p[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(p[1], StandardCharsets.UTF_8));
            }
        }
        return m;
    }

    static String json(Stream<String[]> rows) {
        return rows
                .map(r -> Arrays.stream(r)
                        .map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"")
                                .replaceAll("\\p{Cntrl}", " ") + "\"")
                        .collect(Collectors.joining(",", "[", "]")))
                .collect(Collectors.joining(",", "[", "]"));
    }

    static void send(HttpExchange x, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(code, bytes.length);
        try (var out = x.getResponseBody()) { out.write(bytes); }
    }
}