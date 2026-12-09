package tz.training.telemetry.alarm;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmState;
import tz.training.telemetry.repo.AlarmRepository;
import tz.training.telemetry.web.ApiException;

/**
 * Owns the alarm state machine. All state changes go through here so the rules live in ONE place.
 * <pre>
 *   ACTIVE_UNACKED --ack--> ACTIVE_ACKED --clear--> CLEARED
 *   ACTIVE_UNACKED --clear--> CLEARED_UNACKED --ack--> CLEARED
 *   CLEARED_UNACKED --condition returns--> ACTIVE_UNACKED (same alarm row, no duplicate)
 * </pre>
 */
@Service
public class AlarmService {

    private static final Logger log = LoggerFactory.getLogger(AlarmService.class);

    /** "Open" = anything an operator still has to look at. */
    public static final Set<AlarmState> OPEN_STATES =
            EnumSet.of(AlarmState.ACTIVE_UNACKED, AlarmState.ACTIVE_ACKED, AlarmState.CLEARED_UNACKED);

    private final AlarmRepository repo;

    public AlarmService(AlarmRepository repo) {
        this.repo = repo;
    }

    public Optional<Alarm> findOpenForTag(Long tagId, String code) {
        return repo.findFirstByTagIdAndCodeAndStateInOrderByRaisedAtDesc(tagId, code, OPEN_STATES);
    }

    public Optional<Alarm> findOpenForDevice(Long deviceId, String code) {
        return repo.findFirstByDeviceIdAndCodeAndStateInOrderByRaisedAtDesc(deviceId, code, OPEN_STATES);
    }

    /** Raise a new alarm, or re-activate the open one if the condition came back before it was acked. */
    @Transactional
    public Alarm raise(Optional<Alarm> open, Supplier<Alarm> creator, Instant now) {
        if (open.isPresent()) {
            Alarm a = open.get();
            if (a.getState().isActive()) {
                return a; // already active, nothing to do (no duplicates = no alarm flood)
            }
            a.setState(AlarmState.ACTIVE_UNACKED);
            a.setRaisedAt(now);
            a.setClearedAt(null);
            log.warn("alarm re-activated id={} code={}", a.getId(), a.getCode());
            return repo.save(a);
        }
        Alarm a = repo.save(creator.get());
        log.warn("alarm raised id={} code={} priority={}", a.getId(), a.getCode(), a.getPriority());
        return a;
    }

    /** The process condition went away. Unacked alarms wait for an ack; acked ones are done. */
    @Transactional
    public Alarm clearCondition(Alarm a, Instant now) {
        switch (a.getState()) {
            case ACTIVE_UNACKED -> a.setState(AlarmState.CLEARED_UNACKED);
            case ACTIVE_ACKED -> a.setState(AlarmState.CLEARED);
            default -> {
                return a; // already cleared
            }
        }
        a.setClearedAt(now);
        log.info("alarm cleared id={} code={} state={}", a.getId(), a.getCode(), a.getState());
        return repo.save(a);
    }

    /** Operator acknowledges. Only ACTIVE_UNACKED and CLEARED_UNACKED can be acked. */
    @Transactional
    public Alarm ack(Long id, String user, Instant now) {
        Alarm a = repo.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ALARM_NOT_FOUND", "Alarm " + id + " does not exist"));
        switch (a.getState()) {
            case ACTIVE_UNACKED -> a.setState(AlarmState.ACTIVE_ACKED);
            case CLEARED_UNACKED -> a.setState(AlarmState.CLEARED);
            default -> throw new ApiException(HttpStatus.CONFLICT, "ALARM_ALREADY_ACKED",
                    "Alarm " + id + " is " + a.getState() + " and cannot be acknowledged");
        }
        a.setAckedAt(now);
        a.setAckedBy(user); // username only - it is an audit field, not personal data beyond the login
        log.info("alarm acked id={} by={} newState={}", id, user, a.getState());
        // TODO(trainee): Exercise 7 - alarm shelving/suppression. Add POST /api/alarms/{id}/shelve
        //  (OPERATOR, max 8 h, reason required) and hide shelved alarms from ?active=true.
        return repo.save(a);
    }

    public List<Alarm> list(boolean onlyOpen) {
        return onlyOpen ? repo.findByStateInOrderByRaisedAtDesc(OPEN_STATES) : repo.findAllByOrderByRaisedAtDesc();
    }
}
