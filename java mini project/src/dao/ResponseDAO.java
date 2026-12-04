package dao;

import model.Query;
import model.Response;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * Data Access Object for Department Officer Responses using PreparedStatement.
 */
public class ResponseDAO {

    /**
     * Saves an official response and atomically updates the query status to RESPONDED.
     *
     * @return generated response_id, or -1 if the transaction fails
     */
    public int saveResponseAndMarkResponded(Response response) {
        String insertResponseSql = "INSERT INTO response (query_id, response_text, response_date) VALUES (?, ?, ?)";
        String updateQuerySql = "UPDATE query SET status = ? WHERE id = ?";

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try (PreparedStatement insertPs = conn.prepareStatement(insertResponseSql, Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement updatePs = conn.prepareStatement(updateQuerySql)) {

                insertPs.setInt(1, response.getQueryId());
                insertPs.setString(2, response.getResponseText());
                insertPs.setTimestamp(3, Timestamp.valueOf(response.getResponseDate()));

                int inserted = insertPs.executeUpdate();
                if (inserted == 0) {
                    conn.rollback();
                    return -1;
                }

                int generatedId = -1;
                try (ResultSet keys = insertPs.getGeneratedKeys()) {
                    if (keys.next()) {
                        generatedId = keys.getInt(1);
                        response.setResponseId(generatedId);
                    }
                }

                updatePs.setString(1, Query.STATUS_RESPONDED);
                updatePs.setInt(2, response.getQueryId());
                int updated = updatePs.executeUpdate();
                if (updated == 0) {
                    conn.rollback();
                    return -1;
                }

                conn.commit();
                return generatedId;
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Database error while saving response (rolled back): " + e.getMessage());
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.out.println("Database connection error while saving response: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Retrieves the official response for a given query ID, if present.
     */
    public Response getResponseByQueryId(int queryId) {
        String sql = "SELECT response_id, query_id, response_text, response_date FROM response WHERE query_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, queryId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("response_date");
                    LocalDateTime responseDate = (ts != null) ? ts.toLocalDateTime() : null;
                    return new Response(
                            rs.getInt("response_id"),
                            rs.getInt("query_id"),
                            rs.getString("response_text"),
                            responseDate
                    );
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while fetching response: " + e.getMessage());
        }
        return null;
    }
}
