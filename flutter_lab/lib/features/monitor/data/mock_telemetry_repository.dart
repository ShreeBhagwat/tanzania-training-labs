import 'dart:async';
import 'dart:math';

import '../../../core/auth.dart';
import '../domain/deadband.dart';
import '../domain/telemetry.dart';
import '../domain/telemetry_repository.dart';

/// Simulated water-scheme "PLC": values change every 2 s, filtered by a
/// deadband, plus a watchdog that raises STALE_DATA when the PLC goes quiet.
class MockTelemetryRepository implements TelemetryRepository, PlcSimulator {
  MockTelemetryRepository({
    required this.session,
    this.tick = const Duration(seconds: 2),
    this.staleAfter = const Duration(seconds: 10),
    DateTime Function()? clock,
    int seed = 42,
  })  : _clock = clock ?? DateTime.now,
        _random = Random(seed) {
    final now = _clock();
    _lastPlcUpdate = now;
    _tags = [
      for (final s in _specs)
        TagValue(
          id: s.id,
          name: s.name,
          value: s.start,
          unit: s.unit,
          quality: TagQuality.good,
          timestamp: now,
          kind: s.kind,
        ),
    ];
    _alarms = [
      Alarm(
        id: 'a-1',
        code: 'CL2_LOW',
        message: 'Chlorine residual below 0.3 mg/L at outlet',
        priority: AlarmPriority.medium,
        state: AlarmState.activeUnacked,
        raisedAt: now.subtract(const Duration(minutes: 12)),
      ),
      Alarm(
        id: 'a-2',
        code: 'LVL_HIGH',
        message: 'Reservoir level high (returned to normal)',
        priority: AlarmPriority.low,
        state: AlarmState.clearedUnacked,
        raisedAt: now.subtract(const Duration(hours: 1)),
      ),
    ];
  }

  final Session session;
  final Duration tick;
  final Duration staleAfter;
  final DateTime Function() _clock;
  final Random _random;

  late List<TagValue> _tags;
  late List<Alarm> _alarms;
  late DateTime _lastPlcUpdate;
  final Map<String, DateTime> _lastPublishAt = {};
  bool _plcStopped = false;
  int _ticks = 0;
  int _alarmSeq = 100;

  StreamController<TelemetrySnapshot>? _controller;
  Timer? _timer;

  static const _specs = [
    _Spec('reservoir_level', 'Reservoir level', '%', 72, 1.5, 0.5, 0, 100),
    _Spec('pump_p1', 'Pump P1', '', 1, 0, 0.5, 0, 1, kind: TagKind.digital),
    _Spec('flow_out', 'Outlet flow', 'm³/h', 120, 4, 2, 0, 300),
    _Spec('chlorine', 'Chlorine residual', 'mg/L', 0.45, 0.03, 0.02, 0, 2),
    _Spec('pressure', 'Network pressure', 'bar', 3.2, 0.08, 0.05, 0, 10),
  ];

  @override
  bool get plcStopped => _plcStopped;

  @override
  void setPlcStopped(bool stopped) => _plcStopped = stopped;

  /// Current values (handy in tests).
  TelemetrySnapshot get snapshot =>
      TelemetrySnapshot(tags: List.of(_tags), alarms: List.of(_alarms));

  @override
  Stream<TelemetrySnapshot> watch() {
    _controller ??= StreamController<TelemetrySnapshot>.broadcast(
      onListen: () {
        _controller!.add(snapshot);
        _timer = Timer.periodic(tick, (_) => _onTick());
      },
      onCancel: () {
        _timer?.cancel();
        _timer = null;
      },
    );
    return _controller!.stream;
  }

  /// One PLC scan. Public so tests can drive it without real timers.
  void step() => _onTick();

  void _onTick() {
    final now = _clock();
    var changed = false;
    _ticks++;

    if (!_plcStopped) {
      _lastPlcUpdate = now;
      for (var i = 0; i < _tags.length; i++) {
        final spec = _specs[i];
        final tag = _tags[i];
        final next = _nextRaw(spec, tag.value);
        final last = _lastPublishAt[tag.id] ?? tag.timestamp;
        if (shouldPublish(
          lastPublished: tag.value,
          next: next,
          deadband: spec.deadband,
          sinceLastPublish: now.difference(last),
        )) {
          _tags[i] = tag.copyWith(value: next, timestamp: now, quality: TagQuality.good);
          _lastPublishAt[tag.id] = now;
          changed = true;
        }
      }
    }
    changed = _watchdog(now) || changed;
    if (changed) _controller?.add(snapshot);
  }

  double _nextRaw(_Spec s, double current) {
    if (s.kind == TagKind.digital) {
      // Pump cycles every ~40 s.
      return _ticks % 20 == 0 ? 1 - current : current;
    }
    final delta = (_random.nextDouble() * 2 - 1) * s.step;
    return (current + delta).clamp(s.min, s.max).toDouble();
  }

  /// Raises STALE_DATA if the PLC is silent for > [staleAfter]; clears it
  /// as soon as data flows again.
  // TODO(trainee): Add an OFF-delay: only clear STALE_DATA after data has
  // been flowing again for e.g. 20 s, so a flaky link does not make the
  // alarm "chatter" (raise/clear/raise...). Write a test using `step()` and
  // a fake clock.
  bool _watchdog(DateTime now) {
    final silent = now.difference(_lastPlcUpdate) > staleAfter;
    final idx = _alarms.indexWhere(
        (a) => a.code == 'STALE_DATA' && a.state != AlarmState.clearedUnacked);
    if (silent && idx == -1) {
      _alarms = [
        Alarm(
          id: 'a-${_alarmSeq++}',
          code: 'STALE_DATA',
          message: 'No data from PLC for more than ${staleAfter.inSeconds} s',
          priority: AlarmPriority.high,
          state: AlarmState.activeUnacked,
          raisedAt: now,
        ),
        ..._alarms,
      ];
      return true;
    }
    if (!silent && idx != -1) {
      final a = _alarms[idx];
      _alarms = List.of(_alarms);
      if (a.state == AlarmState.activeAcked) {
        _alarms.removeAt(idx); // cleared + acked = gone
      } else {
        _alarms[idx] = a.copyWith(state: AlarmState.clearedUnacked);
      }
      return true;
    }
    return false;
  }

  @override
  Future<void> acknowledge(String alarmId) async {
    // The mock enforces the role like a real server would. The disabled
    // button in the UI is convenience; THIS check is the security.
    if (session.role != UserRole.operator) throw const ForbiddenException();
    final idx = _alarms.indexWhere((a) => a.id == alarmId);
    if (idx == -1) return;
    final a = _alarms[idx];
    _alarms = List.of(_alarms);
    if (a.state == AlarmState.clearedUnacked) {
      _alarms.removeAt(idx);
    } else if (a.state == AlarmState.activeUnacked) {
      _alarms[idx] = a.copyWith(state: AlarmState.activeAcked);
    }
    _controller?.add(snapshot);
  }

  Future<void> dispose() async {
    _timer?.cancel();
    await _controller?.close();
  }
}

class _Spec {
  const _Spec(this.id, this.name, this.unit, this.start, this.step,
      this.deadband, this.min, this.max,
      {this.kind = TagKind.analog});
  final String id, name, unit;
  final double start, step, deadband, min, max;
  final TagKind kind;
}
