package tz.training.telemetry.requests;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tz.training.telemetry.web.ApiException;

/**
 * Receives citizen service requests from the Flutter app's offline OUTBOX.
 *
 * POST /api/service-requests   any logged-in user, header Idempotency-Key required.
 *   201 Created   first time this key is seen
 *   200 OK        same key again (the phone retried after a lost response): NO duplicate is created
 * GET  /api/service-requests   list what arrived (for the demo).
 *
 * Kept in memory on purpose: the lesson is idempotency, not persistence.
 * TODO(trainee): store requests in a JPA table with a UNIQUE constraint on idempotency_key,
 *  so idempotency survives a server restart and works with several server instances.
 */
@RestController
@RequestMapping("/api/service-requests")
public class ServiceRequestController {

    public record ServiceRequest(String id, String idempotencyKey, String submittedBy,
                                 Instant receivedAt, Map<String, Object> payload) {
    }

    private final Map<String, ServiceRequest> byKey = new ConcurrentHashMap<>();

    @PostMapping
    public ResponseEntity<ServiceRequest> submit(
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody Map<String, Object> payload,
            Authentication auth) {
        if (key == null || key.isBlank() || key.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Send a unique Idempotency-Key header (max 100 chars) with every service request.");
        }
        boolean[] created = {false};
        ServiceRequest saved = byKey.computeIfAbsent(key, k -> {
            created[0] = true;
            return new ServiceRequest(UUID.randomUUID().toString(), k, auth.getName(), Instant.now(), payload);
        });
        return ResponseEntity.status(created[0] ? HttpStatus.CREATED : HttpStatus.OK).body(saved);
    }

    @GetMapping
    public java.util.Collection<ServiceRequest> list() {
        return byKey.values();
    }
}
