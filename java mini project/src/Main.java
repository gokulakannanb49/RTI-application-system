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

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;

/**
 * Console-based Menu-Driven UI for the RTI Application Tracking System.
 */
public class Main {

    private static final Scanner scanner = new Scanner(System.in);

    private static final ApplicantDAO applicantDAO = new ApplicantDAO();
    private static final DepartmentDAO departmentDAO = new DepartmentDAO();
    private static final QueryDAO queryDAO = new QueryDAO();
    private static final ResponseDAO responseDAO = new ResponseDAO();
    private static final QueryQueueManager queueManager = new QueryQueueManager();

    private static Applicant loggedInApplicant = null;

    public static void main(String[] args) {
        System.out.println("====================================================");
        System.out.println("       RTI APPLICATION TRACKING SYSTEM (CLI)        ");
        System.out.println("====================================================");

        if (!checkDatabaseConnection()) {
            System.out.println("Please verify MySQL is running, schema.sql is imported, and DBConnection.java credentials are set.");
            return;
        }

        // Reload all PENDING queries from MySQL into per-department FIFO queues on startup
        reloadQueuesFromDatabase();

        boolean running = true;
        while (running) {
            printMainMenu();
            int choice = readInt("Enter your choice: ");

            switch (choice) {
                case 1:
                    handleApplicantMenu();
                    break;
                case 2:
                    handleDepartmentMenu();
                    break;
                case 3:
                    handleAdminMenu();
                    break;
                case 4:
                    running = false;
                    System.out.println("Thank you for using the RTI Application Tracking System. Goodbye!");
                    break;
                default:
                    System.out.println("Invalid choice. Please select 1-4.");
            }
        }
        scanner.close();
    }

    private static boolean checkDatabaseConnection() {
        try (Connection conn = DBConnection.getConnection()) {
            return conn != null && !conn.isClosed();
        } catch (SQLException e) {
            System.out.println("Unable to connect to MySQL database: " + e.getMessage());
            return false;
        }
    }

    private static void reloadQueuesFromDatabase() {
        List<Department> departments = departmentDAO.getAllDepartments();
        List<Query> pendingQueries = queryDAO.getAllPendingQueriesOrdered();
        queueManager.reloadQueues(departments, pendingQueries);

        System.out.println("\n[Startup] Reloaded " + pendingQueries.size()
                + " PENDING query(s) across " + departments.size() + " department(s) in FIFO order.");
    }

    // ==================== MAIN MENU ====================

    private static void printMainMenu() {
        System.out.println("\n==================== MAIN MENU =====================");
        System.out.println("1. Applicant Menu");
        System.out.println("2. Department Officer Menu");
        System.out.println("3. Admin Menu");
        System.out.println("4. Exit");
        System.out.println("====================================================");
    }

    // ==================== APPLICANT MENU ====================

    private static void handleApplicantMenu() {
        boolean inMenu = true;
        while (inMenu) {
            System.out.println("\n------------------ APPLICANT MENU ------------------");
            if (loggedInApplicant != null) {
                System.out.println("Logged in as: " + loggedInApplicant.getName()
                        + " (ID: " + loggedInApplicant.getId() + ")");
            } else {
                System.out.println("Status: Not logged in");
            }
            System.out.println("1. Register New Applicant");
            System.out.println("2. Login / Lookup Applicant");
            System.out.println("3. File RTI Query (Enqueues in Department Queue)");
            System.out.println("4. Track Query Status / View My Applications");
            System.out.println("5. View Official Response");
            System.out.println("0. Back to Main Menu");
            System.out.println("----------------------------------------------------");

            int choice = readInt("Enter choice: ");
            switch (choice) {
                case 1:
                    registerApplicant();
                    break;
                case 2:
                    loginOrLookupApplicant();
                    break;
                case 3:
                    fileRtiQuery();
                    break;
                case 4:
                    trackMyQueries();
                    break;
                case 5:
                    viewQueryResponse();
                    break;
                case 0:
                    inMenu = false;
                    break;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    private static void registerApplicant() {
        System.out.println("\n--- Register New Applicant ---");
        String name = readNonEmptyString("Full Name: ");
        String email = readValidEmail("Email: ");

        if (applicantDAO.findByEmail(email) != null) {
            System.out.println("An applicant with this email already exists. Please use Login/Lookup.");
            return;
        }

        String phone = readValidPhone("Phone Number (7-15 digits): ");
        String address = readNonEmptyString("Address: ");

        Applicant applicant = new Applicant(name, email, phone, address);
        int id = applicantDAO.registerApplicant(applicant);
        if (id > 0) {
            loggedInApplicant = applicant;
            System.out.println("Registration successful! Your Applicant ID is: " + id);
        } else {
            System.out.println("Failed to register applicant.");
        }
    }

    private static void loginOrLookupApplicant() {
        System.out.println("\n--- Applicant Login / Lookup ---");
        System.out.println("1. Lookup by Applicant ID");
        System.out.println("2. Lookup by Email");
        int option = readInt("Choose lookup method: ");

        Applicant found = null;
        if (option == 1) {
            int id = readInt("Enter Applicant ID: ");
            found = applicantDAO.findById(id);
        } else if (option == 2) {
            String email = readValidEmail("Enter Email: ");
            found = applicantDAO.findByEmail(email);
        } else {
            System.out.println("Invalid lookup option.");
            return;
        }

        if (found != null) {
            loggedInApplicant = found;
            System.out.println("Login successful! Welcome, " + found.getName() + ".");
            System.out.println(found);
        } else {
            System.out.println("Applicant not found.");
        }
    }

    private static boolean ensureApplicantLoggedIn() {
        if (loggedInApplicant != null) {
            return true;
        }
        System.out.println("Please login or lookup your Applicant profile first.");
        loginOrLookupApplicant();
        return loggedInApplicant != null;
    }

    private static void fileRtiQuery() {
        if (!ensureApplicantLoggedIn()) {
            return;
        }

        List<Department> departments = departmentDAO.getAllDepartments();
        if (departments.isEmpty()) {
            System.out.println("No departments available. Ask Admin to add a department first.");
            return;
        }

        System.out.println("\n--- Available Departments ---");
        for (Department d : departments) {
            System.out.printf("  %d. %s (Officer: %s | Pending Queue Size: %d)%n",
                    d.getId(), d.getName(), d.getOfficerName(), queueManager.getQueueSize(d.getId()));
        }

        int deptId = readInt("Select Department ID: ");
        Department selectedDept = departmentDAO.findById(deptId);
        if (selectedDept == null) {
            System.out.println("Invalid Department ID.");
            return;
        }

        String subject = readNonEmptyString("Query Subject: ");
        String description = readNonEmptyString("Query Description: ");

        Query query = new Query(
                loggedInApplicant.getId(),
                deptId,
                subject,
                description,
                LocalDateTime.now(),
                Query.STATUS_PENDING
        );

        int queryId = queryDAO.createQuery(query);
        if (queryId > 0) {
            // ENQUEUE the new PENDING query at the rear of this department's FIFO queue
            queueManager.enqueue(query);
            System.out.println("\nRTI Query filed successfully!");
            System.out.println("Query ID   : " + queryId);
            System.out.println("Department : " + selectedDept.getName());
            System.out.println("Status     : " + query.getStatus());
            System.out.println("Queue Info : Enqueued at position "
                    + queueManager.getQueueSize(deptId) + " in " + selectedDept.getName() + " queue.");
        } else {
            System.out.println("Failed to save RTI query.");
        }
    }

    private static void trackMyQueries() {
        if (!ensureApplicantLoggedIn()) {
            return;
        }

        List<Query> queries = queryDAO.getQueriesByApplicant(loggedInApplicant.getId());
        System.out.println("\n--- Applications for " + loggedInApplicant.getName() + " ---");
        if (queries.isEmpty()) {
            System.out.println("You have not filed any RTI queries yet.");
            return;
        }

        for (Query q : queries) {
            Department dept = departmentDAO.findById(q.getDepartmentId());
            String deptName = (dept != null) ? dept.getName() : ("Dept #" + q.getDepartmentId());
            System.out.printf("ID: %-3d | Dept: %-25s | Status: %-11s | Filed: %s%n",
                    q.getId(), deptName, q.getStatus(), q.getFormattedDateFiled());
            System.out.println("   Subject    : " + q.getSubject());
            System.out.println("   Description: " + q.getDescription());
        }
    }

    private static void viewQueryResponse() {
        if (!ensureApplicantLoggedIn()) {
            return;
        }

        int queryId = readInt("Enter Query ID to view response: ");
        Query query = queryDAO.findById(queryId);
        if (query == null || query.getApplicantId() != loggedInApplicant.getId()) {
            System.out.println("Query not found for your account.");
            return;
        }

        System.out.println("\nQuery #" + query.getId() + " - " + query.getSubject());
        System.out.println("Current Status: " + query.getStatus());

        Response response = responseDAO.getResponseByQueryId(queryId);
        if (response != null) {
            System.out.println("Response ID   : " + response.getResponseId());
            System.out.println("Response Date : " + response.getFormattedResponseDate());
            System.out.println("Official Reply: " + response.getResponseText());
        } else {
            System.out.println("No official response has been submitted yet.");
        }
    }

    // ==================== DEPARTMENT OFFICER MENU ====================

    private static void handleDepartmentMenu() {
        Department selectedDept = selectDepartment();
        if (selectedDept == null) {
            return;
        }

        boolean inMenu = true;
        while (inMenu) {
            System.out.println("\n------------- DEPARTMENT OFFICER MENU --------------");
            System.out.println("Department: " + selectedDept.getName()
                    + " (ID: " + selectedDept.getId() + ", Officer: " + selectedDept.getOfficerName() + ")");
            System.out.println("Pending Queue Size: " + queueManager.getQueueSize(selectedDept.getId()));
            System.out.println("1. View Pending Queue (Size, Peek & All Queued Queries)");
            System.out.println("2. Process Next Query (Dequeue Oldest & Mark IN_PROGRESS)");
            System.out.println("3. Submit Response to IN_PROGRESS Query");
            System.out.println("4. Reject Query");
            System.out.println("5. Switch Department");
            System.out.println("0. Back to Main Menu");
            System.out.println("----------------------------------------------------");

            int choice = readInt("Enter choice: ");
            switch (choice) {
                case 1:
                    queueManager.displayQueue(selectedDept.getId(), selectedDept.getName());
                    break;
                case 2:
                    processNextQuery(selectedDept);
                    break;
                case 3:
                    submitResponseForDepartment(selectedDept);
                    break;
                case 4:
                    rejectQueryForDepartment(selectedDept);
                    break;
                case 5:
                    Department switched = selectDepartment();
                    if (switched != null) {
                        selectedDept = switched;
                    }
                    break;
                case 0:
                    inMenu = false;
                    break;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    private static Department selectDepartment() {
        List<Department> departments = departmentDAO.getAllDepartments();
        if (departments.isEmpty()) {
            System.out.println("No departments exist yet. Please add one via Admin Menu.");
            return null;
        }

        System.out.println("\n--- Select Department ---");
        for (Department d : departments) {
            System.out.printf("  %d. %s (Officer: %s | Pending: %d)%n",
                    d.getId(), d.getName(), d.getOfficerName(), queueManager.getQueueSize(d.getId()));
        }

        int deptId = readInt("Enter Department ID (0 to cancel): ");
        if (deptId == 0) {
            return null;
        }
        Department dept = departmentDAO.findById(deptId);
        if (dept == null) {
            System.out.println("Department not found.");
        }
        return dept;
    }

    private static void processNextQuery(Department dept) {
        // PEEK first to inspect whether there is a query waiting
        Query next = queueManager.peek(dept.getId());
        if (next == null) {
            System.out.println("\nPending queue is empty for " + dept.getName() + ".");
            return;
        }

        // DEQUEUE the oldest query (First-Come-First-Served)
        Query dequeued = queueManager.dequeue(dept.getId());
        if (!queryDAO.updateStatus(dequeued.getId(), Query.STATUS_IN_PROGRESS)) {
            // Re-enqueue if DB update fails so state remains consistent
            queueManager.enqueue(dequeued);
            System.out.println("Failed to update status in database.");
            return;
        }
        dequeued.setStatus(Query.STATUS_IN_PROGRESS);

        Applicant applicant = applicantDAO.findById(dequeued.getApplicantId());
        System.out.println("\n--- Dequeued Oldest Query (FIFO) ---");
        System.out.println("Query ID    : " + dequeued.getId());
        System.out.println("Applicant   : " + (applicant != null ? applicant.getName() : "ID " + dequeued.getApplicantId()));
        System.out.println("Filed On    : " + dequeued.getFormattedDateFiled());
        System.out.println("Subject     : " + dequeued.getSubject());
        System.out.println("Description : " + dequeued.getDescription());
        System.out.println("New Status  : " + dequeued.getStatus());
        System.out.println("Remaining Pending Queue Size: " + queueManager.getQueueSize(dept.getId()));

        System.out.println("\nAction for Query #" + dequeued.getId() + ":");
        System.out.println("1. Write Official Response Now");
        System.out.println("2. Reject This Query Now");
        System.out.println("3. Keep IN_PROGRESS and Return to Menu");
        int action = readInt("Choose action: ");

        if (action == 1) {
            writeAndSaveResponse(dequeued);
        } else if (action == 2) {
            rejectSingleQuery(dequeued);
        } else {
            System.out.println("Query #" + dequeued.getId() + " remains IN_PROGRESS.");
        }
    }

    private static void submitResponseForDepartment(Department dept) {
        List<Query> inProgress = queryDAO.getQueriesByDepartmentAndStatus(dept.getId(), Query.STATUS_IN_PROGRESS);
        if (inProgress.isEmpty()) {
            System.out.println("\nNo IN_PROGRESS queries in " + dept.getName()
                    + ". Use 'Process Next Query' to dequeue a pending query first.");
            return;
        }

        System.out.println("\n--- IN_PROGRESS Queries for " + dept.getName() + " ---");
        for (Query q : inProgress) {
            System.out.printf("  ID: %-3d | Subject: %-30s | Filed: %s%n",
                    q.getId(), q.getSubject(), q.getFormattedDateFiled());
        }

        int queryId = readInt("Enter Query ID to respond to: ");
        Query target = findInList(inProgress, queryId);
        if (target == null) {
            System.out.println("Query ID #" + queryId + " is not IN_PROGRESS in this department.");
            return;
        }

        writeAndSaveResponse(target);
    }

    private static void writeAndSaveResponse(Query query) {
        String responseText = readNonEmptyString("Enter Official Response Text: ");
        Response response = new Response(query.getId(), responseText, LocalDateTime.now());
        int responseId = responseDAO.saveResponseAndMarkResponded(response);

        if (responseId > 0) {
            query.setStatus(Query.STATUS_RESPONDED);
            System.out.println("Response saved (Response ID: " + responseId
                    + ") and Query #" + query.getId() + " marked RESPONDED.");
        } else {
            System.out.println("Failed to save response.");
        }
    }

    private static void rejectQueryForDepartment(Department dept) {
        List<Query> inProgress = queryDAO.getQueriesByDepartmentAndStatus(dept.getId(), Query.STATUS_IN_PROGRESS);
        List<Query> pending = queueManager.getQueuedQueries(dept.getId());

        if (inProgress.isEmpty() && pending.isEmpty()) {
            System.out.println("\nNo PENDING or IN_PROGRESS queries available to reject.");
            return;
        }

        System.out.println("\n--- Rejectable Queries for " + dept.getName() + " ---");
        for (Query q : inProgress) {
            System.out.printf("  ID: %-3d | [IN_PROGRESS] | %s%n", q.getId(), q.getSubject());
        }
        for (Query q : pending) {
            System.out.printf("  ID: %-3d | [PENDING]     | %s%n", q.getId(), q.getSubject());
        }

        int queryId = readInt("Enter Query ID to reject: ");
        Query target = findInList(inProgress, queryId);
        boolean wasPending = false;
        if (target == null) {
            target = findInList(pending, queryId);
            wasPending = (target != null);
        }

        if (target == null) {
            System.out.println("Query ID #" + queryId + " cannot be rejected (not PENDING or IN_PROGRESS in this department).");
            return;
        }

        if (rejectSingleQuery(target) && wasPending) {
            // Keep the in-memory FIFO queue synchronized when a PENDING query is rejected
            queueManager.removeQueryById(dept.getId(), queryId);
        }
    }

    private static boolean rejectSingleQuery(Query query) {
        if (queryDAO.updateStatus(query.getId(), Query.STATUS_REJECTED)) {
            query.setStatus(Query.STATUS_REJECTED);
            System.out.println("Query #" + query.getId() + " has been marked REJECTED.");
            return true;
        }
        System.out.println("Failed to reject query.");
        return false;
    }

    // ==================== ADMIN MENU ====================

    private static void handleAdminMenu() {
        boolean inMenu = true;
        while (inMenu) {
            System.out.println("\n-------------------- ADMIN MENU --------------------");
            System.out.println("1. Add Department");
            System.out.println("2. List All Departments");
            System.out.println("3. Assign / Update Department Officer");
            System.out.println("4. View All Queries");
            System.out.println("5. Reload Pending Queues from Database");
            System.out.println("0. Back to Main Menu");
            System.out.println("----------------------------------------------------");

            int choice = readInt("Enter choice: ");
            switch (choice) {
                case 1:
                    addDepartment();
                    break;
                case 2:
                    listDepartments();
                    break;
                case 3:
                    assignOfficerToDepartment();
                    break;
                case 4:
                    viewAllQueries();
                    break;
                case 5:
                    reloadQueuesFromDatabase();
                    break;
                case 0:
                    inMenu = false;
                    break;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    private static void addDepartment() {
        System.out.println("\n--- Add New Department ---");
        String name = readNonEmptyString("Department Name: ");
        String officerName = readNonEmptyString("Assigned Officer Name: ");

        Department dept = new Department(name, officerName);
        int id = departmentDAO.addDepartment(dept);
        if (id > 0) {
            queueManager.ensureDepartmentQueue(id);
            System.out.println("Department added successfully! ID: " + id);
        } else {
            System.out.println("Failed to add department (name may already exist).");
        }
    }

    private static void listDepartments() {
        List<Department> departments = departmentDAO.getAllDepartments();
        System.out.println("\n--- All Departments ---");
        if (departments.isEmpty()) {
            System.out.println("No departments found.");
            return;
        }

        for (Department d : departments) {
            System.out.printf("ID: %-3d | Name: %-26s | Officer: %-20s | Queue Size: %d%n",
                    d.getId(), d.getName(), d.getOfficerName(), queueManager.getQueueSize(d.getId()));
        }
    }

    private static void assignOfficerToDepartment() {
        listDepartments();
        int deptId = readInt("Enter Department ID to update officer: ");
        Department dept = departmentDAO.findById(deptId);
        if (dept == null) {
            System.out.println("Department not found.");
            return;
        }

        String officerName = readNonEmptyString("Enter New Officer Name: ");
        if (departmentDAO.assignOfficer(deptId, officerName)) {
            System.out.println("Officer updated for " + dept.getName() + " -> " + officerName);
        } else {
            System.out.println("Failed to update officer.");
        }
    }

    private static void viewAllQueries() {
        List<Query> queries = queryDAO.getAllQueries();
        System.out.println("\n--- All RTI Queries in System ---");
        if (queries.isEmpty()) {
            System.out.println("No queries recorded yet.");
            return;
        }

        for (Query q : queries) {
            System.out.printf("ID: %-3d | AppID: %-3d | DeptID: %-3d | Status: %-11s | Filed: %s | Subject: %s%n",
                    q.getId(), q.getApplicantId(), q.getDepartmentId(),
                    q.getStatus(), q.getFormattedDateFiled(), q.getSubject());
        }
    }

    // ==================== INPUT VALIDATION HELPERS ====================

    private static Query findInList(List<Query> list, int queryId) {
        for (Query q : list) {
            if (q.getId() == queryId) {
                return q;
            }
        }
        return null;
    }

    private static int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid number. Please enter a valid integer.");
            }
        }
    }

    private static String readNonEmptyString(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();
            if (!input.isEmpty()) {
                return input;
            }
            System.out.println("Input cannot be empty. Please try again.");
        }
    }

    private static String readValidEmail(String prompt) {
        while (true) {
            String email = readNonEmptyString(prompt);
            int atIdx = email.indexOf('@');
            int dotIdx = email.lastIndexOf('.');
            if (atIdx > 0 && dotIdx > atIdx + 1 && dotIdx < email.length() - 1 && !email.contains(" ")) {
                return email.toLowerCase();
            }
            System.out.println("Invalid email format (example: name@example.com).");
        }
    }

    private static String readValidPhone(String prompt) {
        while (true) {
            String phone = readNonEmptyString(prompt);
            if (phone.matches("\\d{7,15}")) {
                return phone;
            }
            System.out.println("Phone number must contain 7 to 15 digits only.");
        }
    }
}
