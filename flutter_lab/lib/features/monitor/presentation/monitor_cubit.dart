import 'dart:async';

import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../../../core/auth.dart';
import '../domain/telemetry.dart';
import '../domain/telemetry_repository.dart';

enum MonitorStatus { loading, ready, error }

class MonitorState extends Equatable {
  const MonitorState({
    this.status = MonitorStatus.loading,
    this.tags = const [],
    this.alarms = const [],
    this.error,
    this.notice,
    this.role = UserRole.viewer,
    this.plcStopped = false,
    required this.now,
  });

  final MonitorStatus status;
  final List<TagValue> tags;
  final List<Alarm> alarms;

  /// Last fetch error. We KEEP showing old data (greyed) instead of blanking.
  final String? error;

  /// One-off message for a SnackBar (e.g. the 403 on acknowledge).
  final String? notice;
  final UserRole role;
  final bool plcStopped;

  /// "Now" as of the last UI tick — used to decide what is stale.
  final DateTime now;

  static const staleAfter = Duration(seconds: 30);

  bool isStale(TagValue t) => now.difference(t.timestamp) > staleAfter;

  MonitorState copyWith({
    MonitorStatus? status,
    List<TagValue>? tags,
    List<Alarm>? alarms,
    String? Function()? error,
    String? Function()? notice,
    UserRole? role,
    bool? plcStopped,
    DateTime? now,
  }) =>
      MonitorState(
        status: status ?? this.status,
        tags: tags ?? this.tags,
        alarms: alarms ?? this.alarms,
        error: error != null ? error() : this.error,
        notice: notice != null ? notice() : this.notice,
        role: role ?? this.role,
        plcStopped: plcStopped ?? this.plcStopped,
        now: now ?? this.now,
      );

  @override
  List<Object?> get props =>
      [status, tags, alarms, error, notice, role, plcStopped, now];
}

class MonitorCubit extends Cubit<MonitorState> {
  MonitorCubit({
    required this.repository,
    required this.session,
    DateTime Function()? clock,
  })  : _clock = clock ?? DateTime.now,
        super(MonitorState(now: (clock ?? DateTime.now)(), role: session.role)) {
    _sub = repository.watch().listen(
          (snap) => emit(state.copyWith(
            status: MonitorStatus.ready,
            tags: snap.tags,
            alarms: snap.alarms,
            error: () => null,
            now: _clock(),
          )),
          onError: (Object e) => emit(state.copyWith(
            // Only show a full-screen error if we never had data.
            status: state.tags.isEmpty ? MonitorStatus.error : MonitorStatus.ready,
            error: () => e.toString(),
            now: _clock(),
          )),
        );
    // Re-evaluate staleness even when no new data arrives.
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!isClosed) emit(state.copyWith(now: _clock()));
    });
  }

  final TelemetryRepository repository;
  final Session session;
  final DateTime Function() _clock;
  late final StreamSubscription<TelemetrySnapshot> _sub;
  late final Timer _ticker;

  bool get canSimulatePlc => repository is PlcSimulator;

  /// Demo only: in production the role comes from the JWT, not a switch.
  void setRole(UserRole role) {
    session.role = role;
    emit(state.copyWith(role: role));
  }

  void setPlcStopped(bool stopped) {
    if (repository case final PlcSimulator plc) plc.setPlcStopped(stopped);
    emit(state.copyWith(plcStopped: stopped));
  }

  Future<void> acknowledge(String alarmId) async {
    try {
      await repository.acknowledge(alarmId);
      emit(state.copyWith(notice: () => 'Alarm acknowledged'));
    } on ForbiddenException {
      emit(state.copyWith(
          notice: () => '403 Forbidden — your role cannot acknowledge alarms'));
    } on UnauthorizedException {
      emit(state.copyWith(notice: () => '401 Unauthorized — please sign in again'));
    } catch (e) {
      emit(state.copyWith(notice: () => 'Acknowledge failed: $e'));
    }
  }

  void noticeShown() => emit(state.copyWith(notice: () => null));

  @override
  Future<void> close() async {
    _ticker.cancel();
    await _sub.cancel();
    return super.close();
  }
}
