package tz.training.telemetry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** An alarm instance. tagId is null for system alarms such as STALE_DATA (then deviceId is set). */
@Entity
@Table(name = "alarms")
public class Alarm {

    public static final String STALE_DATA = "STALE_DATA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tag_id")
    private Long tagId;

    @Column(name = "device_id")
    private Long deviceId;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 200)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AlarmPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlarmState state;

    @Column(name = "raised_at", nullable = false)
    private Instant raisedAt;
    @Column(name = "acked_at")
    private Instant ackedAt;
    @Column(name = "acked_by", length = 64)
    private String ackedBy;
    @Column(name = "cleared_at")
    private Instant clearedAt;

    protected Alarm() {
    }

    public Alarm(Long tagId, Long deviceId, String code, String message, AlarmPriority priority, Instant raisedAt) {
        this.tagId = tagId;
        this.deviceId = deviceId;
        this.code = code;
        this.message = message;
        this.priority = priority;
        this.raisedAt = raisedAt;
        this.state = AlarmState.ACTIVE_UNACKED;
    }

    public Long getId() { return id; }
    public Long getTagId() { return tagId; }
    public Long getDeviceId() { return deviceId; }
    public String getCode() { return code; }
    public String getMessage() { return message; }
    public AlarmPriority getPriority() { return priority; }
    public AlarmState getState() { return state; }
    public Instant getRaisedAt() { return raisedAt; }
    public Instant getAckedAt() { return ackedAt; }
    public String getAckedBy() { return ackedBy; }
    public Instant getClearedAt() { return clearedAt; }

    public void setState(AlarmState state) { this.state = state; }
    public void setRaisedAt(Instant raisedAt) { this.raisedAt = raisedAt; }
    public void setAckedAt(Instant ackedAt) { this.ackedAt = ackedAt; }
    public void setAckedBy(String ackedBy) { this.ackedBy = ackedBy; }
    public void setClearedAt(Instant clearedAt) { this.clearedAt = clearedAt; }
}
