package queue;

import model.Department;
import model.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Manages per-department FIFO queues of PENDING RTI queries.
 *
 * <p>Data Structure Concept:
 * Each department is mapped to a {@link java.util.Queue} backed by {@link java.util.LinkedList}.
 * Queries are inserted at the rear (enqueue via offer) when filed by an applicant,
 * and removed from the front (dequeue via poll) when processed by a department officer,
 * guaranteeing strict First-In-First-Out (FIFO) order.
 */
public class QueryQueueManager {

    // Maps department_id -> FIFO Queue of PENDING Query objects
    private final Map<Integer, Queue<Query>> departmentQueues = new HashMap<>();

    /**
     * Initializes an empty queue for each department and reloads all PENDING
     * queries from the database in ascending order of date_filed.
     *
     * @param departments    all departments currently in the database
     * @param pendingQueries all PENDING queries sorted oldest-first (date_filed ASC)
     */
    public void reloadQueues(List<Department> departments, List<Query> pendingQueries) {
        departmentQueues.clear();

        // Create an empty LinkedList queue for every existing department
        for (Department dept : departments) {
            departmentQueues.put(dept.getId(), new LinkedList<>());
        }

        // Enqueue each PENDING query into its respective department's queue
        for (Query query : pendingQueries) {
            enqueue(query);
        }
    }

    /**
     * Ensures a queue exists when a new department is added at runtime.
     */
    public void ensureDepartmentQueue(int departmentId) {
        departmentQueues.computeIfAbsent(departmentId, id -> new LinkedList<>());
    }

    /**
     * ENQUEUE: Adds a newly filed PENDING query to the rear of the department's queue.
     *
     * @param query the RTI query to enqueue
     * @return true if added successfully
     */
    public boolean enqueue(Query query) {
        if (query == null) {
            return false;
        }
        Queue<Query> queue = departmentQueues.computeIfAbsent(
                query.getDepartmentId(), id -> new LinkedList<>());
        return queue.offer(query);
    }

    /**
     * DEQUEUE: Removes and returns the oldest PENDING query at the front of the queue.
     *
     * @param departmentId target department ID
     * @return the oldest Query, or null if the department queue is empty
     */
    public Query dequeue(int departmentId) {
        Queue<Query> queue = departmentQueues.get(departmentId);
        if (queue == null || queue.isEmpty()) {
            return null;
        }
        return queue.poll();
    }

    /**
     * PEEK: Inspects the next query to be processed without removing it from the queue.
     *
     * @param departmentId target department ID
     * @return the front Query, or null if the queue is empty
     */
    public Query peek(int departmentId) {
        Queue<Query> queue = departmentQueues.get(departmentId);
        if (queue == null || queue.isEmpty()) {
            return null;
        }
        return queue.peek();
    }

    /**
     * SIZE: Returns the number of PENDING queries waiting in a department's queue.
     */
    public int getQueueSize(int departmentId) {
        Queue<Query> queue = departmentQueues.get(departmentId);
        return (queue == null) ? 0 : queue.size();
    }

    /**
     * Returns a snapshot list of all queued queries in FIFO order (front to rear)
     * for display purposes without modifying the underlying queue.
     */
    public List<Query> getQueuedQueries(int departmentId) {
        Queue<Query> queue = departmentQueues.get(departmentId);
        if (queue == null || queue.isEmpty()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(queue);
    }

    /**
     * Removes a specific PENDING query from the queue (e.g., if rejected directly by ID)
     * so the in-memory queue stays synchronized with the database.
     */
    public boolean removeQueryById(int departmentId, int queryId) {
        Queue<Query> queue = departmentQueues.get(departmentId);
        if (queue == null) {
            return false;
        }
        Iterator<Query> iterator = queue.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getId() == queryId) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    /**
     * Displays the full queue state (size, peek at next item, and all elements in FIFO order).
     */
    public void displayQueue(int departmentId, String departmentName) {
        int size = getQueueSize(departmentId);
        System.out.println("\n--- Pending Queue for " + departmentName + " (Dept ID: " + departmentId + ") ---");
        System.out.println("Queue Size : " + size);

        if (size == 0) {
            System.out.println("Next Query (PEEK): [Queue is empty]");
            System.out.println("No pending RTI queries waiting in this department.");
            return;
        }

        Query nextQuery = peek(departmentId);
        System.out.println("Next Query (PEEK): Query ID #" + nextQuery.getId()
                + " | Subject: " + nextQuery.getSubject()
                + " | Filed: " + nextQuery.getFormattedDateFiled());

        System.out.println("\nAll Queued Queries (Front -> Rear):");
        int position = 1;
        for (Query q : getQueuedQueries(departmentId)) {
            System.out.printf("  %d. [Query #%d] Applicant #%d | %-30s | Filed: %s%n",
                    position++, q.getId(), q.getApplicantId(), q.getSubject(), q.getFormattedDateFiled());
        }
    }
}
