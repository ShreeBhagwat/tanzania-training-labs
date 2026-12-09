package tz.training.telemetry.domain;

/** OPC-style data quality. A BAD value must never be shown as if it were real. */
public enum Quality { GOOD, UNCERTAIN, BAD }
