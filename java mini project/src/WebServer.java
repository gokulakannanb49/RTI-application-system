import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dao.ApplicantDAO;
import dao.DepartmentDAO;
import dao.QueryDAO;
import dao.ResponseDAO;
import model.Applicant;
import model.Department;
import model.Query;
import model.Response;
import queue.QueryQueueManager;
import util.DBConnection;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Lightweight built-in HTTP server exposing a clean Web UI on localhost
 * backed by the same JDBC DAOs and QueryQueueManager FIFO queues.
 */
public class WebServer {

    private static final int DEFAULT_PORT = 8080;
    private static final Object LOCK = new Object();

    private static final ApplicantDAO applicantDAO = new ApplicantDAO();
    private static final DepartmentDAO departmentDAO = new DepartmentDAO();
    private static final QueryDAO queryDAO = new QueryDAO();
    private static final ResponseDAO responseDAO = new ResponseDAO();
    private static final QueryQueueManager queueManager = new QueryQueueManager();

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);

        if (!checkDatabaseConnection()) {
            System.err.println("ERROR: Unable to connect to MySQL database. Verify MySQL is running and DBConnection.java is configured.");
            System.exit(1);
        }

        reloadQueuesFromDatabase();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newFixedThreadPool(4));

        // Static UI routes
        server.createContext("/", exchange -> serveStatic(exchange, "index.html", "text/html; charset=utf-8"));
        server.createContext("/styles.css", exchange -> serveStatic(exchange, "styles.css", "text/css; charset=utf-8"));
        server.createContext("/app.js", exchange -> serveStatic(exchange, "app.js", "application/javascript; charset=utf-8"));

        // API routes
        server.createContext("/api/overview", WebServer::handleOverview);
        server.createContext("/api/applicants/register", WebServer::handleRegisterApplicant);
        server.createContext("/api/applicants/login", WebServer::handleLoginApplicant);
        server.createContext("/api/applicants/queries", WebServer::handleApplicantQueries);
        server.createContext("/api/queries/create", WebServer::handleCreateQuery);
        server.createContext("/api/queries/respond", WebServer::handleRespondQuery);
        server.createContext("/api/queries/reject", WebServer::handleRejectQuery);
        server.createContext("/api/departments/process-next", WebServer::handleProcessNext);
        server.createContext("/api/departments/add", WebServer::handleAddDepartment);
        server.createContext("/api/departments/assign-officer", WebServer::handleAssignOfficer);
        server.createContext("/api/queues/reload", WebServer::handleReloadQueues);

        server.start();
        System.out.println("RTI Application Tracking System Web UI running at: http://localhost:" + port);
    }

    private static int resolvePort(String[] args) {
        if (args.length > 0) {
            try {
                return Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            try {
                return Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return DEFAULT_PORT;
    }

    private static boolean checkDatabaseConnection() {
        try (Connection conn = DBConnection.getConnection()) {
            return conn != null && !conn.isClosed();
        } catch (SQLException e) {
            System.err.println("DB Connection failed: " + e.getMessage());
            return false;
        }
    }

    private static int reloadQueuesFromDatabase() {
        synchronized (LOCK) {
            List<Department> departments = departmentDAO.getAllDepartments();
            List<Query> pendingQueries = queryDAO.getAllPendingQueriesOrdered();
            queueManager.reloadQueues(departments, pendingQueries);
            System.out.println("[WebServer] Loaded " + pendingQueries.size()
                    + " PENDING query(s) across " + departments.size() + " department(s).");
            return pendingQueries.size();
        }
    }

    // ==================== STATIC FILE HANDLER ====================

    private static void serveStatic(HttpExchange exchange, String fileName, String contentType) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"success\":false,\"message\":\"Method not allowed\"}");
            return;
        }

        String path = exchange.getRequestURI().getPath();
        if ("index.html".equals(fileName) && !"/".equals(path) && !"/index.html".equals(path)) {
            sendJson(exchange, 404, "{\"success\":false,\"message\":\"Not found\"}");
            return;
        }

        Path filePath = Paths.get("web", fileName);
        if (!Files.exists(filePath)) {
            sendText(exchange, 404, "text/plain; charset=utf-8", "Missing UI file: " + filePath);
            return;
        }

        byte[] bytes = Files.readAllBytes(filePath);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    // ==================== API HANDLERS ====================

    private static void handleOverview(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "GET")) {
            return;
        }

        synchronized (LOCK) {
            List<Department> departments = departmentDAO.getAllDepartments();
            List<Applicant> applicants = applicantDAO.getAllApplicants();
            List<Query> allQueries = queryDAO.getAllQueries();

            Map<Integer, String> applicantNames = new HashMap<>();
            for (Applicant a : applicants) {
                applicantNames.put(a.getId(), a.getName());
            }

            Map<Integer, String> departmentNames = new HashMap<>();
            for (Department d : departments) {
                departmentNames.put(d.getId(), d.getName());
            }

            int pendingCount = 0;
            int inProgressCount = 0;
            int respondedCount = 0;
            int rejectedCount = 0;
            for (Query q : allQueries) {
                if (Query.STATUS_PENDING.equals(q.getStatus())) {
                    pendingCount++;
                } else if (Query.STATUS_IN_PROGRESS.equals(q.getStatus())) {
                    inProgressCount++;
                } else if (Query.STATUS_RESPONDED.equals(q.getStatus())) {
                    respondedCount++;
                } else if (Query.STATUS_REJECTED.equals(q.getStatus())) {
                    rejectedCount++;
                }
            }

            StringBuilder sb = new StringBuilder();
            sb.append("{\"success\":true,");
            sb.append("\"stats\":{")
              .append("\"totalQueries\":").append(allQueries.size()).append(",")
              .append("\"pending\":").append(pendingCount).append(",")
              .append("\"inProgress\":").append(inProgressCount).append(",")
              .append("\"responded\":").append(respondedCount).append(",")
              .append("\"rejected\":").append(rejectedCount).append(",")
              .append("\"departments\":").append(departments.size()).append(",")
              .append("\"applicants\":").append(applicants.size())
              .append("},");

            sb.append("\"applicants\":[");
            for (int i = 0; i < applicants.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(applicantToJson(applicants.get(i)));
            }
            sb.append("],");

            sb.append("\"departments\":[");
            for (int i = 0; i < departments.size(); i++) {
                if (i > 0) sb.append(",");
                Department d = departments.get(i);
                List<Query> queued = queueManager.getQueuedQueries(d.getId());
                List<Query> inProgress = queryDAO.getQueriesByDepartmentAndStatus(d.getId(), Query.STATUS_IN_PROGRESS);
                Query peeked = queueManager.peek(d.getId());

                sb.append("{")
                  .append("\"id\":").append(d.getId()).append(",")
                  .append("\"name\":").append(jsonStr(d.getName())).append(",")
                  .append("\"officerName\":").append(jsonStr(d.getOfficerName())).append(",")
                  .append("\"queueSize\":").append(queueManager.getQueueSize(d.getId())).append(",")
                  .append("\"peekQuery\":").append(peeked == null ? "null" : enrichedQueryToJson(peeked, applicantNames, departmentNames, null)).append(",")
                  .append("\"queuedQueries\":[");
                for (int j = 0; j < queued.size(); j++) {
                    if (j > 0) sb.append(",");
                    sb.append(enrichedQueryToJson(queued.get(j), applicantNames, departmentNames, null));
                }
                sb.append("],\"inProgressQueries\":[");
                for (int j = 0; j < inProgress.size(); j++) {
                    if (j > 0) sb.append(",");
                    sb.append(enrichedQueryToJson(inProgress.get(j), applicantNames, departmentNames, null));
                }
                sb.append("]}");
            }
            sb.append("],");

            sb.append("\"allQueries\":[");
            for (int i = 0; i < allQueries.size(); i++) {
                if (i > 0) sb.append(",");
                Query q = allQueries.get(i);
                Response resp = Query.STATUS_RESPONDED.equals(q.getStatus())
                        ? responseDAO.getResponseByQueryId(q.getId())
                        : null;
                sb.append(enrichedQueryToJson(q, applicantNames, departmentNames, resp));
            }
            sb.append("]}");

            sendJson(exchange, 200, sb.toString());
        }
    }

    private static void handleRegisterApplicant(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        String name = trimOrEmpty(params.get("name"));
        String email = trimOrEmpty(params.get("email")).toLowerCase();
        String phone = trimOrEmpty(params.get("phone"));
        String address = trimOrEmpty(params.get("address"));

        if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || address.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"All applicant fields are required.\"}");
            return;
        }
        if (!isValidEmail(email)) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Please enter a valid email address.\"}");
            return;
        }
        if (!phone.matches("\\d{7,15}")) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Phone number must contain 7 to 15 digits.\"}");
            return;
        }

        synchronized (LOCK) {
            if (applicantDAO.findByEmail(email) != null) {
                sendJson(exchange, 400, "{\"success\":false,\"message\":\"An applicant with this email is already registered.\"}");
                return;
            }
            Applicant applicant = new Applicant(name, email, phone, address);
            int id = applicantDAO.registerApplicant(applicant);
            if (id <= 0) {
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Database error while registering applicant.\"}");
                return;
            }
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Applicant registered successfully.\",\"applicant\":"
                    + applicantToJson(applicant) + "}");
        }
    }

    private static void handleLoginApplicant(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        String lookup = trimOrEmpty(params.get("lookup"));
        if (lookup.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Enter an Applicant ID or Email.\"}");
            return;
        }

        synchronized (LOCK) {
            Applicant found = null;
            if (lookup.matches("\\d+")) {
                found = applicantDAO.findById(Integer.parseInt(lookup));
            } else {
                found = applicantDAO.findByEmail(lookup.toLowerCase());
            }

            if (found == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"No applicant found matching '" + escapeJson(lookup) + "'.\"}");
                return;
            }
            sendJson(exchange, 200, "{\"success\":true,\"applicant\":" + applicantToJson(found)
                    + ",\"queries\":" + buildApplicantQueriesJson(found.getId()) + "}");
        }
    }

    private static void handleApplicantQueries(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "GET")) {
            return;
        }
        Map<String, String> queryParams = parseQueryString(exchange.getRequestURI().getRawQuery());
        Integer applicantId = parseIntOrNull(queryParams.get("applicantId"));
        if (applicantId == null) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Valid applicantId is required.\"}");
            return;
        }

        synchronized (LOCK) {
            Applicant applicant = applicantDAO.findById(applicantId);
            if (applicant == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Applicant not found.\"}");
                return;
            }
            sendJson(exchange, 200, "{\"success\":true,\"applicant\":" + applicantToJson(applicant)
                    + ",\"queries\":" + buildApplicantQueriesJson(applicantId) + "}");
        }
    }

    private static void handleCreateQuery(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        Integer applicantId = parseIntOrNull(params.get("applicantId"));
        Integer departmentId = parseIntOrNull(params.get("departmentId"));
        String subject = trimOrEmpty(params.get("subject"));
        String description = trimOrEmpty(params.get("description"));

        if (applicantId == null || departmentId == null || subject.isEmpty() || description.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Applicant, department, subject, and description are required.\"}");
            return;
        }

        synchronized (LOCK) {
            if (applicantDAO.findById(applicantId) == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Applicant not found.\"}");
                return;
            }
            Department dept = departmentDAO.findById(departmentId);
            if (dept == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Department not found.\"}");
                return;
            }

            Query query = new Query(applicantId, departmentId, subject, description,
                    LocalDateTime.now(), Query.STATUS_PENDING);
            int id = queryDAO.createQuery(query);
            if (id <= 0) {
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Failed to save query in database.\"}");
                return;
            }

            queueManager.enqueue(query);
            int position = queueManager.getQueueSize(departmentId);
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Query #" + id + " filed and enqueued at position "
                    + position + " in " + escapeJson(dept.getName()) + ".\",\"queryId\":" + id + ",\"queuePosition\":" + position + "}");
        }
    }

    private static void handleProcessNext(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        Integer departmentId = parseIntOrNull(params.get("departmentId"));
        if (departmentId == null) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Valid departmentId is required.\"}");
            return;
        }

        synchronized (LOCK) {
            Department dept = departmentDAO.findById(departmentId);
            if (dept == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Department not found.\"}");
                return;
            }

            Query dequeued = queueManager.dequeue(departmentId);
            if (dequeued == null) {
                sendJson(exchange, 400, "{\"success\":false,\"message\":\"Pending queue is empty for " + escapeJson(dept.getName()) + ".\"}");
                return;
            }

            if (!queryDAO.updateStatus(dequeued.getId(), Query.STATUS_IN_PROGRESS)) {
                queueManager.enqueue(dequeued);
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Failed to update query status in database.\"}");
                return;
            }

            dequeued.setStatus(Query.STATUS_IN_PROGRESS);
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Dequeued oldest query #" + dequeued.getId()
                    + " (marked IN_PROGRESS).\",\"queryId\":" + dequeued.getId()
                    + ",\"remainingQueueSize\":" + queueManager.getQueueSize(departmentId) + "}");
        }
    }

    private static void handleRespondQuery(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        Integer queryId = parseIntOrNull(params.get("queryId"));
        String responseText = trimOrEmpty(params.get("responseText"));

        if (queryId == null || responseText.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Query ID and response text are required.\"}");
            return;
        }

        synchronized (LOCK) {
            Query query = queryDAO.findById(queryId);
            if (query == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Query not found.\"}");
                return;
            }
            if (!Query.STATUS_IN_PROGRESS.equals(query.getStatus())) {
                sendJson(exchange, 400, "{\"success\":false,\"message\":\"Only IN_PROGRESS queries can receive a response. Dequeue the query first.\"}");
                return;
            }

            Response response = new Response(queryId, responseText, LocalDateTime.now());
            int responseId = responseDAO.saveResponseAndMarkResponded(response);
            if (responseId <= 0) {
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Failed to save response.\"}");
                return;
            }
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Official response #" + responseId
                    + " saved and Query #" + queryId + " marked RESPONDED.\"}");
        }
    }

    private static void handleRejectQuery(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        Integer queryId = parseIntOrNull(params.get("queryId"));
        if (queryId == null) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Valid queryId is required.\"}");
            return;
        }

        synchronized (LOCK) {
            Query query = queryDAO.findById(queryId);
            if (query == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Query not found.\"}");
                return;
            }
            if (!Query.STATUS_PENDING.equals(query.getStatus())
                    && !Query.STATUS_IN_PROGRESS.equals(query.getStatus())) {
                sendJson(exchange, 400, "{\"success\":false,\"message\":\"Only PENDING or IN_PROGRESS queries can be rejected.\"}");
                return;
            }

            boolean wasPending = Query.STATUS_PENDING.equals(query.getStatus());
            if (!queryDAO.updateStatus(queryId, Query.STATUS_REJECTED)) {
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Failed to reject query.\"}");
                return;
            }
            if (wasPending) {
                queueManager.removeQueryById(query.getDepartmentId(), queryId);
            }
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Query #" + queryId + " marked REJECTED.\"}");
        }
    }

    private static void handleAddDepartment(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        String name = trimOrEmpty(params.get("name"));
        String officerName = trimOrEmpty(params.get("officerName"));

        if (name.isEmpty() || officerName.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Department name and officer name are required.\"}");
            return;
        }

        synchronized (LOCK) {
            Department dept = new Department(name, officerName);
            int id = departmentDAO.addDepartment(dept);
            if (id <= 0) {
                sendJson(exchange, 400, "{\"success\":false,\"message\":\"Failed to add department (name may already exist).\"}");
                return;
            }
            queueManager.ensureDepartmentQueue(id);
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Department '" + escapeJson(name)
                    + "' added (ID #" + id + ").\"}");
        }
    }

    private static void handleAssignOfficer(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        Map<String, String> params = parseFormBody(exchange);
        Integer departmentId = parseIntOrNull(params.get("departmentId"));
        String officerName = trimOrEmpty(params.get("officerName"));

        if (departmentId == null || officerName.isEmpty()) {
            sendJson(exchange, 400, "{\"success\":false,\"message\":\"Department ID and officer name are required.\"}");
            return;
        }

        synchronized (LOCK) {
            if (departmentDAO.findById(departmentId) == null) {
                sendJson(exchange, 404, "{\"success\":false,\"message\":\"Department not found.\"}");
                return;
            }
            if (!departmentDAO.assignOfficer(departmentId, officerName)) {
                sendJson(exchange, 500, "{\"success\":false,\"message\":\"Failed to update officer name.\"}");
                return;
            }
            sendJson(exchange, 200, "{\"success\":true,\"message\":\"Officer updated to " + escapeJson(officerName) + ".\"}");
        }
    }

    private static void handleReloadQueues(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST")) {
            return;
        }
        int loaded = reloadQueuesFromDatabase();
        sendJson(exchange, 200, "{\"success\":true,\"message\":\"Reloaded " + loaded
                + " PENDING query(s) from MySQL in FIFO order.\"}");
    }

    // ==================== JSON & REQUEST HELPERS ====================

    private static String buildApplicantQueriesJson(int applicantId) {
        List<Query> queries = queryDAO.getQueriesByApplicant(applicantId);
        List<Department> departments = departmentDAO.getAllDepartments();
        Applicant applicant = applicantDAO.findById(applicantId);

        Map<Integer, String> deptNames = new HashMap<>();
        for (Department d : departments) {
            deptNames.put(d.getId(), d.getName());
        }
        Map<Integer, String> appNames = new HashMap<>();
        if (applicant != null) {
            appNames.put(applicant.getId(), applicant.getName());
        }

        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < queries.size(); i++) {
            if (i > 0) sb.append(",");
            Query q = queries.get(i);
            Response resp = Query.STATUS_RESPONDED.equals(q.getStatus())
                    ? responseDAO.getResponseByQueryId(q.getId())
                    : null;
            sb.append(enrichedQueryToJson(q, appNames, deptNames, resp));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String applicantToJson(Applicant a) {
        return "{"
                + "\"id\":" + a.getId() + ","
                + "\"name\":" + jsonStr(a.getName()) + ","
                + "\"email\":" + jsonStr(a.getEmail()) + ","
                + "\"phone\":" + jsonStr(a.getPhone()) + ","
                + "\"address\":" + jsonStr(a.getAddress())
                + "}";
    }

    private static String enrichedQueryToJson(
            Query q,
            Map<Integer, String> applicantNames,
            Map<Integer, String> departmentNames,
            Response response) {
        String applicantName = applicantNames.getOrDefault(q.getApplicantId(), "Applicant #" + q.getApplicantId());
        String departmentName = departmentNames.getOrDefault(q.getDepartmentId(), "Department #" + q.getDepartmentId());

        StringBuilder sb = new StringBuilder("{");
        sb.append("\"id\":").append(q.getId()).append(",")
          .append("\"applicantId\":").append(q.getApplicantId()).append(",")
          .append("\"applicantName\":").append(jsonStr(applicantName)).append(",")
          .append("\"departmentId\":").append(q.getDepartmentId()).append(",")
          .append("\"departmentName\":").append(jsonStr(departmentName)).append(",")
          .append("\"subject\":").append(jsonStr(q.getSubject())).append(",")
          .append("\"description\":").append(jsonStr(q.getDescription())).append(",")
          .append("\"dateFiled\":").append(jsonStr(q.getFormattedDateFiled())).append(",")
          .append("\"status\":").append(jsonStr(q.getStatus())).append(",");

        if (response != null) {
            sb.append("\"response\":{")
              .append("\"responseId\":").append(response.getResponseId()).append(",")
              .append("\"queryId\":").append(response.getQueryId()).append(",")
              .append("\"responseText\":").append(jsonStr(response.getResponseText())).append(",")
              .append("\"responseDate\":").append(jsonStr(response.getFormattedResponseDate()))
              .append("}");
        } else {
            sb.append("\"response\":null");
        }
        sb.append("}");
        return sb.toString();
    }

    private static boolean requireMethod(HttpExchange exchange, String expected) throws IOException {
        if (!expected.equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"success\":false,\"message\":\"Expected " + expected + " request.\"}");
            return false;
        }
        return true;
    }

    private static Map<String, String> parseFormBody(HttpExchange exchange) throws IOException {
        String body = readStream(exchange.getRequestBody());
        return parseQueryString(body);
    }

    private static Map<String, String> parseQueryString(String raw) throws UnsupportedEncodingException {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        String[] pairs = raw.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf('=');
            if (idx >= 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name());
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name());
                map.put(key, val);
            }
        }
        return map;
    }

    private static String readStream(InputStream is) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int n;
        while ((n = is.read(chunk)) != -1) {
            buffer.write(chunk, 0, n);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String json) throws IOException {
        sendText(exchange, statusCode, "application/json; charset=utf-8", json);
    }

    private static void sendText(HttpExchange exchange, int statusCode, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String jsonStr(String value) {
        return value == null ? "null" : "\"" + escapeJson(value) + "\"";
    }

    private static String escapeJson(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b");  break;
                case '\f': out.append("\\f");  break;
                case '\n': out.append("\\n");  break;
                case '\r': out.append("\\r");  break;
                case '\t': out.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        return out.toString();
    }

    private static String trimOrEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private static Integer parseIntOrNull(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isValidEmail(String email) {
        int atIdx = email.indexOf('@');
        int dotIdx = email.lastIndexOf('.');
        return atIdx > 0 && dotIdx > atIdx + 1 && dotIdx < email.length() - 1 && !email.contains(" ");
    }
}
