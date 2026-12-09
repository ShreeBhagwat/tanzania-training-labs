import 'package:equatable/equatable.dart';

enum TagQuality { good, uncertain, bad }

enum TagKind { analog, digital }

/// One measured value from the plant (via PLC -> gateway -> backend).
class TagValue extends Equatable {
  const TagValue({
    required this.id,
    required this.name,
    required this.value,
    required this.unit,
    required this.quality,
    required this.timestamp,
    this.kind = TagKind.analog,
  });

  /// Accepts the backend_lab shape ({tagId, name, unit, value, quality, ts})
  /// as well as the simpler {id, ..., timestamp} shape used in tests.
  /// A tag with no value yet (value: null) is shown as BAD quality, never as 0.
  factory TagValue.fromJson(Map<String, dynamic> j) {
    final unit = j['unit'] as String? ?? '';
    final raw = j['value'] as num?;
    return TagValue(
      id: (j['id'] ?? j['tagId']).toString(),
      name: j['name'] as String,
      value: raw?.toDouble() ?? double.nan,
      unit: unit,
      quality: raw == null
          ? TagQuality.bad
          : TagQuality.values.byName(
              (j['quality'] as String? ?? 'uncertain').toLowerCase()),
      timestamp: DateTime.parse((j['timestamp'] ?? j['ts']) as String),
      kind: j['kind'] == 'digital' || const {'bool', 'on/off'}.contains(unit.toLowerCase())
          ? TagKind.digital
          : TagKind.analog,
    );
  }

  final String id;
  final String name;
  final double value;
  final String unit;
  final TagQuality quality;

  /// When the SOURCE measured it — not when the phone received it.
  final DateTime timestamp;
  final TagKind kind;

  String get displayValue => kind == TagKind.digital
      ? (value >= 0.5 ? 'RUNNING' : 'STOPPED')
      : '${value.toStringAsFixed(value.abs() >= 100 ? 0 : 2)} $unit'.trim();

  TagValue copyWith({double? value, TagQuality? quality, DateTime? timestamp}) =>
      TagValue(
        id: id,
        name: name,
        value: value ?? this.value,
        unit: unit,
        quality: quality ?? this.quality,
        timestamp: timestamp ?? this.timestamp,
        kind: kind,
      );

  @override
  List<Object?> get props => [id, value, quality, timestamp];
}

enum AlarmPriority { low, medium, high, critical }

/// ISA-18.2 style alarm states (simplified).
enum AlarmState { activeUnacked, activeAcked, clearedUnacked }

class Alarm extends Equatable {
  const Alarm({
    required this.id,
    required this.code,
    required this.message,
    required this.priority,
    required this.state,
    required this.raisedAt,
  });

  factory Alarm.fromJson(Map<String, dynamic> j) => Alarm(
        id: j['id'].toString(), // backend_lab sends a numeric id
        code: j['code'] as String? ?? '',
        message: j['message'] as String,
        priority: AlarmPriority.values.byName((j['priority'] as String).toLowerCase()),
        state: switch (j['state'] as String) {
          'ACTIVE_UNACKED' => AlarmState.activeUnacked,
          'ACTIVE_ACKED' => AlarmState.activeAcked,
          'CLEARED_UNACKED' => AlarmState.clearedUnacked,
          final s => throw FormatException('Unknown alarm state $s'),
        },
        raisedAt: DateTime.parse(j['raisedAt'] as String),
      );

  final String id;
  final String code;
  final String message;
  final AlarmPriority priority;
  final AlarmState state;
  final DateTime raisedAt;

  bool get needsAck =>
      state == AlarmState.activeUnacked || state == AlarmState.clearedUnacked;

  String get stateLabel => switch (state) {
        AlarmState.activeUnacked => 'ACTIVE_UNACKED',
        AlarmState.activeAcked => 'ACTIVE_ACKED',
        AlarmState.clearedUnacked => 'CLEARED_UNACKED',
      };

  Alarm copyWith({AlarmState? state}) => Alarm(
        id: id,
        code: code,
        message: message,
        priority: priority,
        state: state ?? this.state,
        raisedAt: raisedAt,
      );

  @override
  List<Object?> get props => [id, state, priority, message];
}

/// What the screen shows at one moment.
class TelemetrySnapshot {
  const TelemetrySnapshot({required this.tags, required this.alarms});
  final List<TagValue> tags;
  final List<Alarm> alarms;
}
