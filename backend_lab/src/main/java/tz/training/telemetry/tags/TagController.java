package tz.training.telemetry.tags;

import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.training.telemetry.domain.Tag;

/** Read-only tag endpoints, any logged-in role. */
@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final TagQueryService service;

    public TagController(TagQueryService service) {
        this.service = service;
    }

    @GetMapping
    public List<Tag> all() {
        return service.all();
    }

    @GetMapping("/latest")
    public List<TagDtos.LatestValue> latest() {
        return service.latest();
    }

    /** e.g. /api/tags/1/readings?from=2026-12-09T06:00:00Z&to=2026-12-09T08:00:00Z&bucket=5m */
    @GetMapping("/{id}/readings")
    public TagDtos.History readings(@PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String bucket) {
        return service.history(id, from, to, bucket);
    }

    /** Simple moving average of the last N stored samples: /api/tags/1/sma?window=10 */
    @GetMapping("/{id}/sma")
    public TagDtos.MovingAverage sma(@PathVariable Long id, @RequestParam(defaultValue = "10") int window) {
        return service.movingAverage(id, window);
    }
}
