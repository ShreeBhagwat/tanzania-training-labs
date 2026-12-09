-- =====================================================================================
-- Read-only VIEWS for browsing the data in Adminer (http://localhost:8081) without SQL.
-- They appear in Adminer's left menu next to the tables: click one, then "Select data".
--
-- Times are shown in local time. Change 'Asia/Kolkata' below if you are elsewhere
-- (Tanzania: 'Africa/Dar_es_Salaam'). Newest rows come first.
--
-- Runs automatically on a fresh volume (02-views.sql). To (re)apply by hand:
--   docker exec -i telemetry-lab-postgres psql -U telemetry -d telemetry < db/views.sql
-- The app uses ddl-auto: validate, which only checks its own tables, so views are safe.
-- =====================================================================================

-- Every alarm, newest acknowledgement / raise first. Ack an alarm in Flutter, refresh, it is on top.
CREATE OR REPLACE VIEW v_alarm_log AS
SELECT a.id,
       a.code,
       a.priority,
       a.state,
       a.acked_by,
       a.acked_at   AT TIME ZONE 'Asia/Kolkata' AS acked_at_local,
       a.raised_at  AT TIME ZONE 'Asia/Kolkata' AS raised_at_local,
       a.cleared_at AT TIME ZONE 'Asia/Kolkata' AS cleared_at_local,
       a.message
FROM alarms a
ORDER BY COALESCE(a.acked_at, a.raised_at) DESC;

-- Alarms that still need attention (same rule as the Flutter Monitor tab and Grafana).
CREATE OR REPLACE VIEW v_open_alarms AS
SELECT id, code, priority, state, acked_by, acked_at_local, raised_at_local, message
FROM v_alarm_log
WHERE state <> 'CLEARED';

-- Latest value per tag, with age and a stale flag (older than 60 s = stale, like the app).
CREATE OR REPLACE VIEW v_latest_values AS
SELECT t.id AS tag_id,
       t.name,
       round(r.value::numeric, 3)                       AS value,
       t.unit,
       r.quality,
       r.ts AT TIME ZONE 'Asia/Kolkata'                 AS ts_local,
       round(extract(epoch FROM now() - r.ts))::int     AS age_seconds,
       (r.ts < now() - interval '60 seconds')           AS stale
FROM tags t
LEFT JOIN LATERAL (
    SELECT value, quality, ts FROM readings
    WHERE tag_id = t.id ORDER BY ts DESC LIMIT 1
) r ON true
ORDER BY t.id;

-- The last 500 stored readings with tag names (uses ix_readings_ts_brin / ix_readings_tag_ts).
CREATE OR REPLACE VIEW v_recent_readings AS
SELECT r.id,
       t.name,
       round(r.value::numeric, 3)       AS value,
       t.unit,
       r.quality,
       r.ts AT TIME ZONE 'Asia/Kolkata' AS ts_local
FROM readings r
JOIN tags t ON t.id = r.tag_id
ORDER BY r.ts DESC
LIMIT 500;

GRANT SELECT ON v_alarm_log, v_open_alarms, v_latest_values, v_recent_readings TO grafana_reader;
