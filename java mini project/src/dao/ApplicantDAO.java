package dao;

import model.Applicant;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Applicant CRUD operations using PreparedStatement.
 */
public class ApplicantDAO {

    /**
     * Registers a new applicant in the database and populates its generated ID.
     *
     * @return generated applicant ID, or -1 if insertion failed
     */
    public int registerApplicant(Applicant applicant) {
        String sql = "INSERT INTO applicant (name, email, phone, address) VALUES (?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, applicant.getName());
            ps.setString(2, applicant.getEmail());
            ps.setString(3, applicant.getPhone());
            ps.setString(4, applicant.getAddress());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        int id = keys.getInt(1);
                        applicant.setId(id);
                        return id;
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while registering applicant: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Looks up an applicant by primary key ID.
     */
    public Applicant findById(int id) {
        String sql = "SELECT id, name, email, phone, address FROM applicant WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while finding applicant by ID: " + e.getMessage());
        }
        return null;
    }

    /**
     * Looks up an applicant by unique email address (used for login/lookup).
     */
    public Applicant findByEmail(String email) {
        String sql = "SELECT id, name, email, phone, address FROM applicant WHERE email = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while finding applicant by email: " + e.getMessage());
        }
        return null;
    }

    /**
     * Retrieves all registered applicants.
     */
    public List<Applicant> getAllApplicants() {
        List<Applicant> applicants = new ArrayList<>();
        String sql = "SELECT id, name, email, phone, address FROM applicant ORDER BY id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                applicants.add(mapRow(rs));
            }
        } catch (SQLException e) {
            System.out.println("Database error while listing applicants: " + e.getMessage());
        }
        return applicants;
    }

    private Applicant mapRow(ResultSet rs) throws SQLException {
        return new Applicant(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("address")
        );
    }
}
