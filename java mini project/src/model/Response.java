package model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * POJO representing an official Response written by a Department Officer.
 */
public class Response {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private int responseId;
    private int queryId;
    private String responseText;
    private LocalDateTime responseDate;

    public Response() {
    }

    public Response(int queryId, String responseText, LocalDateTime responseDate) {
        this.queryId = queryId;
        this.responseText = responseText;
        this.responseDate = responseDate;
    }

    public Response(int responseId, int queryId, String responseText, LocalDateTime responseDate) {
        this.responseId = responseId;
        this.queryId = queryId;
        this.responseText = responseText;
        this.responseDate = responseDate;
    }

    public int getResponseId() {
        return responseId;
    }

    public void setResponseId(int responseId) {
        this.responseId = responseId;
    }

    public int getQueryId() {
        return queryId;
    }

    public void setQueryId(int queryId) {
        this.queryId = queryId;
    }

    public String getResponseText() {
        return responseText;
    }

    public void setResponseText(String responseText) {
        this.responseText = responseText;
    }

    public LocalDateTime getResponseDate() {
        return responseDate;
    }

    public void setResponseDate(LocalDateTime responseDate) {
        this.responseDate = responseDate;
    }

    public String getFormattedResponseDate() {
        return responseDate != null ? responseDate.format(FORMATTER) : "N/A";
    }

    @Override
    public String toString() {
        return String.format("Response [ID=%d, QueryID=%d, Date=%s, Text='%s']",
                responseId, queryId, getFormattedResponseDate(), responseText);
    }
}
