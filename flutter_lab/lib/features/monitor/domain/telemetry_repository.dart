import 'telemetry.dart';

/// Read-mostly access to plant data. Note what is NOT here: no
/// `startPump()`, no `setValve()`. Mobile is MONITOR, NOT CONTROL — control
/// stays in the SCADA/HMI on site, behind interlocks and a trained operator.
abstract interface class TelemetryRepository {
  /// Emits a fresh snapshot whenever data changes (mock) or every poll (http).
  Stream<TelemetrySnapshot> watch();

  /// Acknowledging is "I have seen this alarm", NOT a control action.
  /// Throws UnauthorizedException (401) or ForbiddenException (403).
  Future<void> acknowledge(String alarmId);
}

/// Extra controls only the mock offers, for classroom demos.
abstract interface class PlcSimulator {
  bool get plcStopped;
  void setPlcStopped(bool stopped);
}
