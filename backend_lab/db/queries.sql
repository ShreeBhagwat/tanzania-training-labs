-- =====================================================================================
--  Teaching queries - run with:  psql -h localhost -U telemetry -d telemetry   (password: telemetry)
--  then  \i db/queries.sql   or copy/paste one at a time.  \timing on  shows execution time.
-- =====================================================================================

-- Q1. Latest value per tag with DISTINCT ON (Postgres-only, very handy).
--     DISTINCT ON keeps the FIRST row per tag_id according to the ORDER BY.
SELECT DISTINCT ON (r.tag_id)
       t.name, r.value, t.unit, r.quality, r.ts, now() - r.ts AS age
FROM readings r
JOIN tags t ON t.id = r.tag_id
ORDER BY r.tag_id, r.ts DESC;

-- Q2. 5-minute averages for the reservoir level over the last 2 hours (date_bin, PG14+).
--     TimescaleDB equivalent: time_bucket('5 minutes', ts).
SELECT date_bin('5 minutes', r.ts, TIMESTAMPTZ '2000-01-01') AS bucket,
       round(avg(r.value)::numeric, 2) AS avg_level,
       min(r.value) AS min_level,
       max(r.value) AS max_level,
       count(*) AS samples
FROM readings r
JOIN tags t ON t.id = r.tag_id
WHERE t.name = 'R1_LEVEL'
  AND r.ts >= now() - interval '2 hours'
GROUP BY bucket
ORDER BY bucket;

-- Q3. Alarm counts by priority per day (last 7 days) - a classic management KPI.
SELECT date_trunc('day', raised_at AT TIME ZONE 'Africa/Dar_es_Salaam') AS day_eat,
       priority,
       count(*) AS alarms
FROM alarms
WHERE raised_at >= now() - interval '7 days'
GROUP BY 1, 2
ORDER BY 1, 2;

-- Q4. Alarm flood check (ISA-18.2 guideline: > 10 alarms per 10 minutes per operator = flood).
--     We have one operator console, so we count all alarms per 10-minute window.
SELECT date_bin('10 minutes', raised_at, TIMESTAMPTZ '2000-01-01') AS window_start,
       count(*) AS alarms_in_window,
       count(*) > 10 AS is_flood
FROM alarms
WHERE raised_at >= now() - interval '24 hours'
GROUP BY 1
HAVING count(*) > 10
ORDER BY 1 DESC;

-- Q5. Stale devices: no data for more than 60 seconds (same rule as the STALE_DATA alarm).
SELECT code, name, last_seen_at, now() - last_seen_at AS silent_for
FROM devices
WHERE last_seen_at IS NULL OR last_seen_at < now() - interval '60 seconds';

-- Q6. Open alarms an operator still has to look at, oldest first, with how long they have waited.
SELECT a.id, a.priority, a.code, a.state, a.raised_at, now() - a.raised_at AS waiting
FROM alarms a
WHERE a.state <> 'CLEARED'
ORDER BY CASE a.priority WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'MEDIUM' THEN 3 ELSE 4 END,
         a.raised_at;

-- Q7. Mean time to acknowledge per priority (are operators responding?).
SELECT priority,
       count(*) AS acked,
       avg(acked_at - raised_at) AS mean_time_to_ack,
       max(acked_at - raised_at) AS worst
FROM alarms
WHERE acked_at IS NOT NULL
GROUP BY priority;

-- Q8. "Chattering" detector: alarm codes raised more than 5 times in the last hour.
--     Fix = longer on/off-delay, deadband or hysteresis - not "ignore it".
SELECT code, count(*) AS raises_last_hour
FROM alarms
WHERE raised_at >= now() - interval '1 hour'
GROUP BY code
HAVING count(*) > 5
ORDER BY 2 DESC;

-- Q9. Deadband effectiveness: stored rows per tag in the last hour (the sim sends 1800 per tag/hour).
SELECT t.name, t.deadband, count(r.id) AS stored_last_hour,
       round(100.0 * count(r.id) / 1800, 1) AS pct_of_raw
FROM tags t
LEFT JOIN readings r ON r.tag_id = t.id AND r.ts >= now() - interval '1 hour'
GROUP BY t.name, t.deadband
ORDER BY t.name;

-- Q10. EXPLAIN example. Run it, look for "Index Scan using ix_readings_tag_ts" vs "Seq Scan".
EXPLAIN (ANALYZE, BUFFERS)
SELECT ts, value
FROM readings
WHERE tag_id = 1 AND ts >= now() - interval '1 hour'
ORDER BY ts DESC;

-- TODO(trainee): Exercise 5 - index experiment.
--   1) DROP INDEX ix_readings_tag_ts;  re-run Q10 and note the plan + time (Seq Scan? Bitmap on BRIN?).
--   2) Generate more data so the difference is visible:
--        INSERT INTO readings (tag_id, ts, value, quality)
--        SELECT 1, now() - (g || ' seconds')::interval, random()*100, 'GOOD'
--        FROM generate_series(1, 1000000) g;
--        ANALYZE readings;
--   3) CREATE INDEX ix_readings_tag_ts ON readings (tag_id, ts DESC);  re-run Q10 and compare.
--   4) Bonus: try a covering index  ... ON readings (tag_id, ts DESC) INCLUDE (value)  -> "Index Only Scan"?
