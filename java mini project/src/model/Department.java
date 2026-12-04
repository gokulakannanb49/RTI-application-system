package model;

/**
 * POJO representing a Government Department handling RTI queries.
 */
public class Department {
    private int id;
    private String name;
    private String officerName;

    public Department() {
    }

    public Department(String name, String officerName) {
        this.name = name;
        this.officerName = officerName;
    }

    public Department(int id, String name, String officerName) {
        this.id = id;
        this.name = name;
        this.officerName = officerName;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getOfficerName() {
        return officerName;
    }

    public void setOfficerName(String officerName) {
        this.officerName = officerName;
    }

    @Override
    public String toString() {
        return String.format("Department [ID=%d, Name=%s, Officer=%s]", id, name, officerName);
    }
}
