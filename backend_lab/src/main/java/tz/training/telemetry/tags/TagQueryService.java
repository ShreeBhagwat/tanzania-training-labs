package tz.training.telemetry.tags;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.training.telemetry.config.TelemetryProperties;
import tz.training.telemetry.domain.Reading;
import tz.training.telemetry.domain.Tag;
import tz.training.telemetry.repo.ReadingRepository;
import tz.training.telemetry.repo.TagRepository;
import tz.training.telemetry.web.ApiException;

@Service
@Transactional(readOnly = true)
public class TagQueryService {

    private static final Pattern BUCKET = Pattern.compile("^(\\d{1,4})([smhd])$");
    private static final int MAX_POINTS = 5000;
    private static final Duration MAX_RANGE = Duration.ofDays(31);

    private final TagRepository tags;
    private final ReadingRepository readings;
    private final TelemetryProperties props;
    private final Clock clock;

    public TagQueryService(TagRepository tags, ReadingRepository readings, TelemetryProperties props, Clock clock) {
        this.tags = tags;
        this.readings = readings;
        this.props = props;
        this.clock = clock;
    }

    public List<Tag> all() {
        return tags.findAllByOrderByIdAsc();
    }

    public List<TagDtos.LatestValue> latest() {
        Instant now = clock.instant();
        List<TagDtos.LatestValue> out = new ArrayList<>();
        // N small queries (one per tag) is fine for a few hundred tags. On Postgres the one-query
        // version is "SELECT DISTINCT ON (tag_id) ... ORDER BY tag_id, ts DESC" (see db/queries.sql).
        for (Tag t : tags.findAllByOrderByIdAsc()) {
            out.add(readings.findFirstByTagIdOrderByTsDesc(t.getId())
                    .map(r -> {
                        long age = Duration.between(r.getTs(), now).getSeconds();
                        return new TagDtos.LatestValue(t.getId(), t.getName(), t.getUnit(), r.getValue(),
                                r.getQuality(), r.getTs(), age, age > props.staleAfterSeconds());
                    })
                    .orElse(new TagDtos.LatestValue(t.getId(), t.getName(), t.getUnit(), null, null, null, null, true)));
        }
        return out;
    }

    /**
     * Historical query. Without {@code bucket}: raw stored points. With {@code bucket=5m}: averages.
     *
     * <p>Bucketing is done in Java so the SAME code works on H2 and PostgreSQL. In production on
     * Postgres you would push it into the database (far less data over the wire):
     * <pre>
     *   SELECT date_bin('5 minutes', ts, TIMESTAMPTZ '2000-01-01') AS bucket, avg(value)
     *   FROM readings WHERE tag_id = ? AND ts >= ? AND ts < ? GROUP BY 1 ORDER BY 1;
     * </pre>
     * or {@code time_bucket('5 minutes', ts)} with TimescaleDB (continuous aggregates even better).
     */
    public TagDtos.History history(Long tagId, Instant from, Instant to, String bucket) {
        Tag tag = tags.findById(tagId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "Tag " + tagId + " does not exist"));
        Instant end = to != null ? to : clock.instant();
        Instant start = from != null ? from : end.minus(Duration.ofHours(1));
        if (!start.isBefore(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_RANGE", "'from' must be before 'to'");
        }
        if (Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_RANGE", "range must be at most 31 days");
        }
        List<Reading> rows = readings.findByTagIdAndTsGreaterThanEqualAndTsLessThanOrderByTsAsc(tagId, start, end);

        // TODO(trainee): Exercise 9 - when running the postgres profile, replace this Java bucketing with a
        //  native date_bin() query (see db/queries.sql Q2) and compare response time for 7 days of data.
        if (bucket == null || bucket.isBlank()) {
            if (rows.size() > MAX_POINTS) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_POINTS",
                        rows.size() + " points; use a bucket (e.g. bucket=5m) or a shorter range");
            }
            return new TagDtos.History(tagId, tag.getUnit(), start, end, null,
                    rows.stream().map(r -> new TagDtos.Point(r.getTs(), r.getValue(), r.getQuality())).toList());
        }
        long bucketMs = parseBucket(bucket).toMillis();
        if (Duration.between(start, end).toMillis() / bucketMs > MAX_POINTS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_POINTS", "bucket too small for this range");
        }
        Map<Long, double[]> acc = new TreeMap<>(); // bucketStartMs -> [sum, min, max, count]
        for (Reading r : rows) {
            long key = Math.floorDiv(r.getTs().toEpochMilli(), bucketMs) * bucketMs;
            double[] a = acc.computeIfAbsent(key, k -> new double[] {0, Double.MAX_VALUE, -Double.MAX_VALUE, 0});
            a[0] += r.getValue();
            a[1] = Math.min(a[1], r.getValue());
            a[2] = Math.max(a[2], r.getValue());
            a[3]++;
        }
        List<TagDtos.Bucket> buckets = acc.entrySet().stream()
                .map(e -> new TagDtos.Bucket(Instant.ofEpochMilli(e.getKey()), e.getValue()[0] / e.getValue()[3],
                        e.getValue()[1], e.getValue()[2], (int) e.getValue()[3]))
                .toList();
        // Note: an EMPTY bucket is simply missing (a gap) - we never invent values for missing time.
        return new TagDtos.History(tagId, tag.getUnit(), start, end, bucket, buckets);
    }

    /** Simple moving average of the last {@code window} STORED samples. */
    public TagDtos.MovingAverage movingAverage(Long tagId, int window) {
        Tag tag = tags.findById(tagId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "Tag " + tagId + " does not exist"));
        if (window < 1 || window > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_WINDOW", "window must be 1..1000");
        }
        List<Reading> last = readings.findLatest(tagId, PageRequest.of(0, window));
        Double avg = last.isEmpty() ? null : last.stream().mapToDouble(Reading::getValue).average().orElseThrow();
        return new TagDtos.MovingAverage(tagId, tag.getUnit(), window, last.size(), avg);
    }

    static Duration parseBucket(String s) {
        Matcher m = BUCKET.matcher(s.trim());
        if (!m.matches() || Integer.parseInt(m.group(1)) == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_BUCKET", "bucket must look like 30s, 5m, 1h or 1d");
        }
        long n = Long.parseLong(m.group(1));
        return switch (m.group(2)) {
            case "s" -> Duration.ofSeconds(n);
            case "m" -> Duration.ofMinutes(n);
            case "h" -> Duration.ofHours(n);
            default -> Duration.ofDays(n);
        };
    }
}
