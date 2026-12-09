package tz.training.telemetry.alarm;

import java.time.Clock;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.training.telemetry.domain.Alarm;

/**
 * GET  /api/alarms?active=true   any logged-in user. active=true returns everything an operator still
 *                                has to look at: ACTIVE_UNACKED, ACTIVE_ACKED and CLEARED_UNACKED.
 * POST /api/alarms/{id}/ack      OPERATOR or ADMIN (VIEWER -> 403, no token -> 401).
 */
@RestController
@RequestMapping("/api/alarms")
public class AlarmController {

    private final AlarmService service;
    private final Clock clock;

    public AlarmController(AlarmService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @GetMapping
    public List<Alarm> list(@RequestParam(defaultValue = "false") boolean active) {
        return service.list(active);
    }

    @PostMapping("/{id}/ack")
    public Alarm ack(@PathVariable Long id, Authentication auth) {
        // The username comes from the verified JWT, never from the request body.
        return service.ack(id, auth.getName(), clock.instant());
    }

    // TODO(trainee): Exercise 6 - live alarms for the Flutter app without polling.
    //  Add GET /api/stream/alarms returning an SseEmitter (produces = text/event-stream).
    //  Keep a CopyOnWriteArrayList<SseEmitter>, and publish an event from AlarmService.raise/clear/ack.
    //  Remember: EventSource in browsers cannot send an Authorization header - discuss options.
}
