import 'package:flutter_test/flutter_test.dart';
import 'package:service_lab/core/auth.dart';
import 'package:service_lab/features/monitor/data/mock_telemetry_repository.dart';
import 'package:service_lab/features/monitor/domain/deadband.dart';
import 'package:service_lab/features/monitor/domain/telemetry.dart';

void main() {
  group('deadband', () {
    bool publish(double? last, double next, {int secs = 2}) => shouldPublish(
        lastPublished: last,
        next: next,
        deadband: 0.5,
        sinceLastPublish: Duration(seconds: secs));

    test('first value is always published', () => expect(publish(null, 41), isTrue));
    test('tiny change is suppressed', () => expect(publish(41.0, 41.2), isFalse));
    test('change >= deadband is published', () {
      expect(publish(41.0, 41.5), isTrue);
      expect(publish(41.0, 40.4), isTrue); // works downwards too
    });
    test('integrity update after max silence', () {
      expect(publish(41.0, 41.1, secs: 10), isTrue);
    });
  });

  test('mock PLC raises STALE_DATA after 10 s of silence and clears on resume', () {
    var now = DateTime(2026, 1, 1, 8);
    final repo = MockTelemetryRepository(session: Session(), clock: () => now);
    bool hasStale(AlarmState s) =>
        repo.snapshot.alarms.any((a) => a.code == 'STALE_DATA' && a.state == s);

    repo.setPlcStopped(true);
    now = now.add(const Duration(seconds: 8));
    repo.step();
    expect(hasStale(AlarmState.activeUnacked), isFalse);

    now = now.add(const Duration(seconds: 4)); // 12 s silent
    repo.step();
    expect(hasStale(AlarmState.activeUnacked), isTrue);

    repo.setPlcStopped(false);
    now = now.add(const Duration(seconds: 2));
    repo.step();
    expect(hasStale(AlarmState.clearedUnacked), isTrue);
  });

  // TODO(trainee): Write a test "VIEWER cannot acknowledge": create
  // MockTelemetryRepository(session: Session(UserRole.viewer)) and expect
  // `repo.acknowledge('a-1')` to throw a ForbiddenException (the 403 case).
  // Then switch the session to OPERATOR and check the alarm becomes ACTIVE_ACKED.
}
