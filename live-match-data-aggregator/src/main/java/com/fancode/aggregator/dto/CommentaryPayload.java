package com.fancode.aggregator.dto;

public class CommentaryPayload {

    private String ballId;
    private int sequence;
    private int revision;
    private int innings;
    private int over;
    private int ball;
    private String text;
    private String occurredAt;

    public CommentaryPayload() {}

    public CommentaryPayload(String ballId, int sequence, int revision, int innings,
                             int over, int ball, String text, String occurredAt) {
        this.ballId = ballId;
        this.sequence = sequence;
        this.revision = revision;
        this.innings = innings;
        this.over = over;
        this.ball = ball;
        this.text = text;
        this.occurredAt = occurredAt;
    }

    public String getBallId() { return ballId; }
    public void setBallId(String ballId) { this.ballId = ballId; }

    public int getSequence() { return sequence; }
    public void setSequence(int sequence) { this.sequence = sequence; }

    public int getRevision() { return revision; }
    public void setRevision(int revision) { this.revision = revision; }

    public int getInnings() { return innings; }
    public void setInnings(int innings) { this.innings = innings; }

    public int getOver() { return over; }
    public void setOver(int over) { this.over = over; }

    public int getBall() { return ball; }
    public void setBall(int ball) { this.ball = ball; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public String getOccurredAt() { return occurredAt; }
    public void setOccurredAt(String occurredAt) { this.occurredAt = occurredAt; }
}
