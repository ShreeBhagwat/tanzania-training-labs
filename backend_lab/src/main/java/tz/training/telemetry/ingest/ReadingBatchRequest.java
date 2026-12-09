package tz.training.telemetry.ingest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import tz.training.telemetry.domain.Quality;

/**
 * Body of POST /api/readings. Example:
 * <pre>
 * {"readings":[{"tagId":1,"ts":"2026-12-09T07:30:00Z","value":13824,"quality":"GOOD"}]}
 * </pre>
 * {@code value} is the RAW PLC value; the server scales it to engineering units.
 */
public record ReadingBatchRequest(
        @NotEmpty(message = "must contain at least one reading")
        @Size(max = 1000, message = "at most 1000 readings per batch")
        List<@Valid @NotNull Item> readings) {

    public record Item(
            @NotNull Long tagId,
            @NotNull Instant ts,
            @NotNull @FiniteNumber Double value,
            Quality quality) {

        public Quality qualityOrGood() {
            return quality == null ? Quality.GOOD : quality;
        }
    }
}
