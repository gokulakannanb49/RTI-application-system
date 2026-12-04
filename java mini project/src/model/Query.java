package model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * POJO representing an RTI Query filed by an Applicant to a Department.
 */
public class Query {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_RESPONDED = "RESPONDED";
    public static final String STATUS_REJECTED = "REJECTED";

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private int id;
    private int applicantId;
    private int departmentId;
    private String subject;
    private String description;
    private LocalDateTime dateFiled;
    private String status;

    public Query() {
    }

    public Query(int applicantId, int departmentId, String subject, String description,
                 LocalDateTime dateFiled, String status) {
        this.applicantId = applicantId;
        this.departmentId = departmentId;
        this.subject = subject;
        this.description = description;
        this.dateFiled = dateFiled;
        this.status = status;
    }

    public Query(int id, int applicantId, int departmentId, String subject, String description,
                 LocalDateTime dateFiled, String status) {
        this.id = id;
        this.applicantId = applicantId;
        this.departmentId = departmentId;
        this.subject = subject;
        this.description = description;
        this.dateFiled = dateFiled;
        this.status = status;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getApplicantId() {
        return applicantId;
    }

    public void setApplicantId(int applicantId) {
        this.applicantId = applicantId;
    }

    public int getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(int departmentId) {
        this.departmentId = departmentId;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getDateFiled() {
        return dateFiled;
    }

    public void setDateFiled(LocalDateTime dateFiled) {
        this.dateFiled = dateFiled;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFormattedDateFiled() {
        return dateFiled != null ? dateFiled.format(FORMATTER) : "N/A";
    }

    @Override
    public String toString() {
        return String.format(
                "Query [ID=%d, ApplicantID=%d, DeptID=%d, Subject='%s', Filed=%s, Status=%s]",
                id, applicantId, departmentId, subject, getFormattedDateFiled(), status);
    }
}
