package dao;

import model.Query;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for RTI Query operations using PreparedStatement.
 */
public class QueryDAO {

    /**
     * Saves a newly filed RTI query to the database and sets its generated ID.
     *
     * @return generated query ID, or -1 on failure
     */
    public int createQuery(Query query) {
        String sql = "INSERT INTO query (applicant_id, department_id, subject, description, date_filed, status) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, query.getApplicantId());
            ps.setInt(2, query.getDepartmentId());
            ps.setString(3, query.getSubject());
            ps.setString(4, query.getDescription());
            ps.setTimestamp(5, Timestamp.valueOf(query.getDateFiled()));
            ps.setString(6, query.getStatus());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        int id = keys.getInt(1);
                        query.setId(id);
                        return id;
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while creating query: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Finds a query by its ID.
     */
    public Query findById(int queryId) {
        String sql = "SELECT id, applicant_id, department_id, subject, description, date_filed, status "
                   + "FROM query WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, queryId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while finding query: " + e.getMessage());
        }
        return null;
    }

    /**
     * Returns all queries filed by a specific applicant.
     */
    public List<Query> getQueriesByApplicant(int applicantId) {
        List<Query> queries = new ArrayList<>();
        String sql = "SELECT id, applicant_id, department_id, subject, description, date_filed, status "
                   + "FROM query WHERE applicant_id = ? ORDER BY date_filed DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, applicantId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    queries.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while fetching applicant queries: " + e.getMessage());
        }
        return queries;
    }

    /**
     * Returns queries for a specific department filtered by status (oldest first).
     */
    public List<Query> getQueriesByDepartmentAndStatus(int departmentId, String status) {
        List<Query> queries = new ArrayList<>();
        String sql = "SELECT id, applicant_id, department_id, subject, description, date_filed, status "
                   + "FROM query WHERE department_id = ? AND status = ? ORDER BY date_filed ASC, id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, departmentId);
            ps.setString(2, status);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    queries.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while fetching department queries: " + e.getMessage());
        }
        return queries;
    }

    /**
     * Fetches all PENDING queries across all departments ordered by date_filed ASC
     * so startup queue reloading preserves strict FIFO order.
     */
    public List<Query> getAllPendingQueriesOrdered() {
        List<Query> pendingQueries = new ArrayList<>();
        String sql = "SELECT id, applicant_id, department_id, subject, description, date_filed, status "
                   + "FROM query WHERE status = ? ORDER BY date_filed ASC, id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, Query.STATUS_PENDING);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    pendingQueries.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while loading pending queries: " + e.getMessage());
        }
        return pendingQueries;
    }

    /**
     * Returns every query in the system (for Admin overview).
     */
    public List<Query> getAllQueries() {
        List<Query> queries = new ArrayList<>();
        String sql = "SELECT id, applicant_id, department_id, subject, description, date_filed, status "
                   + "FROM query ORDER BY date_filed DESC, id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                queries.add(mapRow(rs));
            }
        } catch (SQLException e) {
            System.out.println("Database error while fetching all queries: " + e.getMessage());
        }
        return queries;
    }

    /**
     * Updates the status of an RTI query (PENDING, IN_PROGRESS, RESPONDED, REJECTED).
     */
    public boolean updateStatus(int queryId, String newStatus) {
        String sql = "UPDATE query SET status = ? WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, newStatus);
            ps.setInt(2, queryId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Database error while updating query status: " + e.getMessage());
        }
        return false;
    }

    private Query mapRow(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("date_filed");
        LocalDateTime dateFiled = (ts != null) ? ts.toLocalDateTime() : null;

        return new Query(
                rs.getInt("id"),
                rs.getInt("applicant_id"),
                rs.getInt("department_id"),
                rs.getString("subject"),
                rs.getString("description"),
                dateFiled,
                rs.getString("status")
        );
    }
}
