package tz.training.telemetry.tags;

import java.time.Instant;
import tz.training.telemetry.domain.Quality;

/** Response shapes for the tag endpoints (kept separate from JPA entities on purpose). */
public final class TagDtos {

    private TagDtos() {
    }

    /**
     * Latest value of a tag. {@code stale=true} means the value is older than the stale threshold:
     * the Flutter app should show it GREY (or "--"), never as a live value.
     */
    public record LatestValue(Long tagId, String name, String unit, Double value, Quality quality,
                              Instant ts, Long ageSeconds, boolean stale) {
    }

    public record Point(Instant ts, double value, Quality quality) {
    }

    /** One time bucket: average/min/max of the stored samples inside [bucketStart, bucketStart+bucket). */
    public record Bucket(Instant bucketStart, double avg, double min, double max, int count) {
    }

    public record History(Long tagId, String unit, Instant from, Instant to, String bucket,
                          java.util.List<?> points) {
    }

    public record MovingAverage(Long tagId, String unit, int window, int samples, Double average) {
    }
}
