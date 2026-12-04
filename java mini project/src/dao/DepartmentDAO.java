package dao;

import model.Department;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for Department operations using PreparedStatement.
 */
public class DepartmentDAO {

    /**
     * Adds a new department with an assigned officer name.
     *
     * @return generated department ID, or -1 on failure
     */
    public int addDepartment(Department department) {
        String sql = "INSERT INTO department (name, officer_name) VALUES (?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, department.getName());
            ps.setString(2, department.getOfficerName());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        int id = keys.getInt(1);
                        department.setId(id);
                        return id;
                    }
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while adding department: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Retrieves all departments sorted by ID.
     */
    public List<Department> getAllDepartments() {
        List<Department> departments = new ArrayList<>();
        String sql = "SELECT id, name, officer_name FROM department ORDER BY id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                departments.add(mapRow(rs));
            }
        } catch (SQLException e) {
            System.out.println("Database error while listing departments: " + e.getMessage());
        }
        return departments;
    }

    /**
     * Finds a department by its ID.
     */
    public Department findById(int id) {
        String sql = "SELECT id, name, officer_name FROM department WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.out.println("Database error while finding department: " + e.getMessage());
        }
        return null;
    }

    /**
     * Assigns or updates the officer name for a given department.
     */
    public boolean assignOfficer(int departmentId, String officerName) {
        String sql = "UPDATE department SET officer_name = ? WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, officerName);
            ps.setInt(2, departmentId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Database error while assigning officer: " + e.getMessage());
        }
        return false;
    }

    private Department mapRow(ResultSet rs) throws SQLException {
        return new Department(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("officer_name")
        );
    }
}
