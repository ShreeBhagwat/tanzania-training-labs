package tz.training.telemetry.domain;

/** Alarm priority (ISA-18.2 style). Keep CRITICAL rare or operators stop trusting it. */
public enum AlarmPriority { LOW, MEDIUM, HIGH, CRITICAL }
