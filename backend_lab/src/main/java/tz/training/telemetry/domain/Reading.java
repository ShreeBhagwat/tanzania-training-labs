package tz.training.telemetry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** One stored sample, already in engineering units. */
@Entity
@Table(name = "readings", indexes = @Index(name = "ix_readings_tag_ts", columnList = "tag_id, ts"))
public class Reading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tag_id", nullable = false)
    private Long tagId;

    /** Source timestamp (when the PLC/gateway sampled it), always UTC. */
    @Column(nullable = false)
    private Instant ts;

    @Column(nullable = false)
    private double value;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Quality quality;

    protected Reading() {
    }

    public Reading(Long tagId, Instant ts, double value, Quality quality) {
        this.tagId = tagId;
        this.ts = ts;
        this.value = value;
        this.quality = quality;
    }

    public Long getId() { return id; }
    public Long getTagId() { return tagId; }
    public Instant getTs() { return ts; }
    public double getValue() { return value; }
    public Quality getQuality() { return quality; }
}
