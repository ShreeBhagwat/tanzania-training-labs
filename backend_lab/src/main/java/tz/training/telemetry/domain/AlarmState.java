package tz.training.telemetry.domain;

/**
 * Alarm lifecycle (simplified ISA-18.2):
 * <pre>
 *   ACTIVE_UNACKED --ack--> ACTIVE_ACKED --condition clears--> CLEARED
 *   ACTIVE_UNACKED --condition clears--> CLEARED_UNACKED --ack--> CLEARED
 * </pre>
 * An alarm that cleared by itself still needs an operator to acknowledge it,
 * so nobody misses a short event that happened during a tea break.
 */
public enum AlarmState {
    ACTIVE_UNACKED, ACTIVE_ACKED, CLEARED_UNACKED, CLEARED;

    public boolean isActive() {
        return this == ACTIVE_UNACKED || this == ACTIVE_ACKED;
    }
}
