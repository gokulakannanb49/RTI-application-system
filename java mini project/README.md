# RTI Application Tracking System (Java + JDBC + MySQL)

A console-based (CLI) college mini project built with **Java (JDK 8+)**, **JDBC**, **MySQL**, and the **Queue (`java.util.Queue` / `LinkedList`)** data structure following the **DAO (Data Access Object)** pattern.

---

## Project Structure

```text
java mini project/
├── lib/                        # Place mysql-connector-j-x.x.x.jar here
├── sql/
│   └── schema.sql              # MySQL database, tables, FKs, and sample data
├── src/
│   ├── Main.java               # Console menu-driven UI
│   ├── WebServer.java          # Built-in HTTP server for localhost Web UI
│   ├── model/
│   │   ├── Applicant.java
│   │   ├── Department.java
│   │   ├── Query.java
│   │   └── Response.java
│   ├── util/
│   │   └── DBConnection.java   # JDBC connection helper
│   ├── dao/
│   │   ├── ApplicantDAO.java
│   │   ├── DepartmentDAO.java
│   │   ├── QueryDAO.java
│   │   └── ResponseDAO.java
│   └── queue/
│       └── QueryQueueManager.java  # Map<Integer, Queue<Query>> FIFO manager
├── web/                        # Clear Web UI (HTML, CSS, JS)
│   ├── index.html
│   ├── styles.css
│   └── app.js
└── README.md
```

---

## Setup & Execution Steps

1. **Install Prerequisites**
   - JDK 8 or higher (`java -version`, `javac -version`)
   - MySQL Server 8.0+
   - MySQL Connector/J (`mysql-connector-j-x.x.x.jar`)

2. **Create Database & Sample Data**
   ```bash
   mysql -u root -p < sql/schema.sql
   ```

3. **Add MySQL Connector/J JAR**
   - Create a `lib/` folder in the project root and copy `mysql-connector-j-x.x.x.jar` into it.
   - *(In Eclipse/IntelliJ: Right-click Project -> Build Path / Module Settings -> Libraries -> Add External JARs.)*

4. **Configure Database Credentials**
   - Open `src/util/DBConnection.java` and update `PASSWORD` (and `USER`/`URL` if needed), **or** set environment variables `RTI_DB_URL`, `RTI_DB_USER`, and `RTI_DB_PASSWORD`.

5. **Compile & Run from Terminal**
   - **macOS / Linux:**
     ```bash
     mkdir -p out
     javac -cp "lib/*" -d out src/model/*.java src/util/*.java src/dao/*.java src/queue/*.java src/Main.java src/WebServer.java

     # Option A: Launch the Web UI on http://localhost:8080
     java -cp "out:lib/*" WebServer 8080

     # Option B: Launch the Console CLI
     java -cp "out:lib/*" Main
     ```
   - **Windows (Command Prompt / PowerShell):**
     ```cmd
     mkdir out
     javac -cp "lib/*" -d out src\model\*.java src\util\*.java src\dao\*.java src\queue\*.java src\Main.java src\WebServer.java

     REM Option A: Launch the Web UI on http://localhost:8080
     java -cp "out;lib/*" WebServer 8080

     REM Option B: Launch the Console CLI
     java -cp "out;lib/*" Main
     ```

---

## How the Queue Concept is Used (Viva Notes)

- **Interface & Implementation:** Each department has a `Queue<Query>` implemented using `java.util.LinkedList`, stored in `Map<Integer, Queue<Query>>` (`departmentQueues`) keyed by `department_id`.
- **FIFO Fairness:** Under Right to Information (RTI) rules, older applications should be addressed before newer ones. A FIFO Queue ensures **First-Come, First-Served** processing per department.
- **Core Queue Operations:**
  - **Enqueue (`offer`):** When an applicant submits a query, it is saved in MySQL with `status = 'PENDING'` and added to the **rear** of that department's queue.
  - **Peek (`peek`):** Officers can inspect the oldest waiting query at the **front** of the queue without removing it.
  - **Dequeue (`poll`):** When an officer chooses *Process Next Query*, the oldest query is removed from the front of the queue and its DB status is updated to `IN_PROGRESS`.
  - **Size (`size`):** Displays the backlog count of pending queries in each department.
  - **Startup Reload:** On startup, `QueryDAO.getAllPendingQueriesOrdered()` fetches all `PENDING` rows ordered by `date_filed ASC, id ASC` and re-enqueues them so the in-memory queues reflect the persistent database state.

---

## ER Diagram Description

- **APPLICANT** (`id` PK, `name`, `email` UNIQUE, `phone`, `address`, `created_at`)
  - **1 : N** relationship with **QUERY** ("Applicant files many Queries")
- **DEPARTMENT** (`id` PK, `name` UNIQUE, `officer_name`)
  - **1 : N** relationship with **QUERY** ("Department receives many Queries")
- **QUERY** (`id` PK, `applicant_id` FK -> `applicant.id`, `department_id` FK -> `department.id`, `subject`, `description`, `date_filed`, `status`)
  - **1 : 0..1** relationship with **RESPONSE** ("Query receives at most one official Response")
- **RESPONSE** (`response_id` PK, `query_id` FK & UNIQUE -> `query.id`, `response_text`, `response_date`)

---

## Project Abstract & Report Outline

### Abstract
The **RTI Application Tracking System** is a Java-based console application designed to digitize and streamline the filing, queuing, and resolution of Right to Information (RTI) applications. Using JDBC and MySQL for persistent storage, the system enforces fair, First-In-First-Out (FIFO) processing of pending queries within each government department via `java.util.Queue` (`LinkedList`). Applicants can register, file queries, track real-time statuses (`PENDING`, `IN_PROGRESS`, `RESPONDED`, `REJECTED`), and read official replies, while department officers process applications strictly in chronological order and administrators manage departments and officer assignments.

### Suggested College Report Chapters
1. **Introduction** (Problem Statement, Objectives, Scope)
2. **System Analysis** (Existing vs. Proposed System, Hardware & Software Requirements)
3. **System Design** (Architecture / DAO Pattern, ER Diagram, Database Schema, Queue Data Structure Design)
4. **Implementation** (Module descriptions: `model`, `util`, `dao`, `queue`, `Main`)
5. **Testing & Sample Output** (Test cases for registration, enqueue, dequeue, response, rejection, and startup reload)
6. **Conclusion & Future Enhancements** (Role-based authentication, deadline alerts/30-day SLA tracking, GUI/Web interface)
