package tz.training.telemetry.ingest;

/** What happened to a batch: how many were stored and how many the deadband filtered out. */
public record IngestResult(int received, int stored, int skippedByDeadband) {
}
