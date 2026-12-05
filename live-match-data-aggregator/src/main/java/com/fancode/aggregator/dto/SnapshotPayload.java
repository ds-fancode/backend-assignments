package com.fancode.aggregator.dto;

public class SnapshotPayload {

    private int sequence;
    private int revision;
    private String status;
    private int innings;
    private int runs;
    private int wickets;
    private String overs;
    private String asOf;

    public SnapshotPayload() {}

    public SnapshotPayload(int sequence, int revision, String status, int innings,
                           int runs, int wickets, String overs, String asOf) {
        this.sequence = sequence;
        this.revision = revision;
        this.status = status;
        this.innings = innings;
        this.runs = runs;
        this.wickets = wickets;
        this.overs = overs;
        this.asOf = asOf;
    }

    public int getSequence() { return sequence; }
    public void setSequence(int sequence) { this.sequence = sequence; }

    public int getRevision() { return revision; }
    public void setRevision(int revision) { this.revision = revision; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }

    public int getRuns() { return runs; }
    public void setRuns(int runs) { this.runs = runs; }

    public int getWickets() { return wickets; }
    public void setWickets(int wickets) { this.wickets = wickets; }

    public String getOvers() { return overs; }
    public void setOvers(String overs) { this.overs = overs; }

    public String getAsOf() { return asOf; }
    public void setAsOf(String asOf) { this.asOf = asOf; }
}
