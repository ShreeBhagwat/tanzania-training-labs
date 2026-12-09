package tz.training.telemetry.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A tag = one signal of a device (SCADA vocabulary). Raw values from the PLC are scaled
 * linearly to engineering units: raw [rawMin..rawMax] -> eng [engMin..engMax].
 * Example: Siemens S7 analog input 0..27648 counts -> 0..100 % reservoir level.
 *
 * <p>If {@code plcAlarmCoil} is set, the tag is a boolean alarm coil from the PLC and the
 * {@code AlarmEngine} turns it into a real alarm using {@code onDelaySeconds}/{@code offDelaySeconds}.
 */
@Entity
@Table(name = "tags")
public class Tag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false)
    private Long deviceId;

    @Column(nullable = false, unique = true, length = 64)
    private String name;

    @Column(nullable = false, length = 16)
    private String unit;

    @Column(name = "raw_min", nullable = false)
    private double rawMin;
    @Column(name = "raw_max", nullable = false)
    private double rawMax;
    @Column(name = "eng_min", nullable = false)
    private double engMin;
    @Column(name = "eng_max", nullable = false)
    private double engMax;

    /** Do not store a new value if |new - lastStored| < deadband (engineering units). 0 = store all. */
    @Column(nullable = false)
    private double deadband;

    /** Alarm code if this boolean tag is a PLC alarm coil (e.g. "R1_LEVEL_HH"), otherwise null. */
    @Column(name = "plc_alarm_coil", length = 64)
    private String plcAlarmCoil;

    @Enumerated(EnumType.STRING)
    @Column(name = "alarm_priority", length = 16)
    private AlarmPriority alarmPriority;

    @Column(name = "alarm_message", length = 200)
    private String alarmMessage;

    /** Coil must stay TRUE this long before the alarm is raised (filters chatter). */
    @Column(name = "on_delay_seconds", nullable = false)
    private int onDelaySeconds;

    /** Coil must stay FALSE this long before the alarm clears (prevents flicker). */
    @Column(name = "off_delay_seconds", nullable = false)
    private int offDelaySeconds;

    protected Tag() {
    }

    public Tag(Long deviceId, String name, String unit, double rawMin, double rawMax,
               double engMin, double engMax, double deadband) {
        this.deviceId = deviceId;
        this.name = name;
        this.unit = unit;
        this.rawMin = rawMin;
        this.rawMax = rawMax;
        this.engMin = engMin;
        this.engMax = engMax;
        this.deadband = deadband;
    }

    /** Fluent helper to turn this tag into a PLC alarm coil. */
    public Tag asAlarmCoil(String code, AlarmPriority priority, String message, int onDelay, int offDelay) {
        this.plcAlarmCoil = code;
        this.alarmPriority = priority;
        this.alarmMessage = message;
        this.onDelaySeconds = onDelay;
        this.offDelaySeconds = offDelay;
        return this;
    }

    public Long getId() { return id; }
    public Long getDeviceId() { return deviceId; }
    public String getName() { return name; }
    public String getUnit() { return unit; }
    public double getRawMin() { return rawMin; }
    public double getRawMax() { return rawMax; }
    public double getEngMin() { return engMin; }
    public double getEngMax() { return engMax; }
    public double getDeadband() { return deadband; }
    public String getPlcAlarmCoil() { return plcAlarmCoil; }
    public AlarmPriority getAlarmPriority() { return alarmPriority; }
    public String getAlarmMessage() { return alarmMessage; }
    public int getOnDelaySeconds() { return onDelaySeconds; }
    public int getOffDelaySeconds() { return offDelaySeconds; }
    public void setOnDelaySeconds(int s) { this.onDelaySeconds = s; }
    public void setOffDelaySeconds(int s) { this.offDelaySeconds = s; }
}
