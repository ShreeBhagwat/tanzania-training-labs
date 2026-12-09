package tz.training.telemetry.ingest;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Batch ingest from a field gateway (role GATEWAY or ADMIN, see SecurityConfig). */
@RestController
@RequestMapping("/api/readings")
public class ReadingController {

    private final ReadingIngestService service;

    public ReadingController(ReadingIngestService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public IngestResult ingest(@Valid @RequestBody ReadingBatchRequest body) {
        return service.ingest(body.readings());
    }
}
