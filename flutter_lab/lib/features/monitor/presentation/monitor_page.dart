import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/auth.dart';
import '../domain/telemetry.dart';
import 'monitor_cubit.dart';

class MonitorPage extends StatelessWidget {
  const MonitorPage({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Water scheme monitor')),
      body: BlocConsumer<MonitorCubit, MonitorState>(
        listenWhen: (a, b) => b.notice != null && a.notice != b.notice,
        listener: (context, state) {
          ScaffoldMessenger.of(context)
              .showSnackBar(SnackBar(content: Text(state.notice!)));
          context.read<MonitorCubit>().noticeShown();
        },
        builder: (context, state) => switch (state.status) {
          MonitorStatus.loading =>
            const Center(child: CircularProgressIndicator()),
          MonitorStatus.error => _FullError(message: state.error ?? 'Unknown error'),
          MonitorStatus.ready => _MonitorBody(state: state),
        },
      ),
    );
  }
}

class _FullError extends StatelessWidget {
  const _FullError({required this.message});
  final String message;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text('Cannot load telemetry.\n$message\nRetrying every 5 s…',
              textAlign: TextAlign.center),
        ),
      );
}

class _MonitorBody extends StatelessWidget {
  const _MonitorBody({required this.state});
  final MonitorState state;

  @override
  Widget build(BuildContext context) {
    final cubit = context.read<MonitorCubit>();
    final theme = Theme.of(context);
    return ListView(
      padding: const EdgeInsets.only(bottom: 24),
      children: [
        // NO pump start/stop or setpoint buttons on purpose.
        Container(
          color: theme.colorScheme.secondaryContainer,
          padding: const EdgeInsets.all(10),
          child: const Text(
            'Mobile is monitor, not control. Pump and valve commands stay on '
            'the site SCADA/HMI.',
          ),
        ),
        if (state.error != null)
          Container(
            color: theme.colorScheme.errorContainer,
            padding: const EdgeInsets.all(10),
            child: Text('Connection problem — showing last known values. '
                '(${state.error})'),
          ),
        Padding(
          padding: const EdgeInsets.all(12),
          child: Wrap(
            spacing: 12,
            runSpacing: 8,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              const Text('Role (demo):'),
              SegmentedButton<UserRole>(
                segments: const [
                  ButtonSegment(value: UserRole.viewer, label: Text('VIEWER')),
                  ButtonSegment(value: UserRole.operator, label: Text('OPERATOR')),
                ],
                selected: {state.role},
                onSelectionChanged: (s) => cubit.setRole(s.first),
              ),
              if (cubit.canSimulatePlc)
                FilterChip(
                  label: const Text('Simulate PLC stop'),
                  selected: state.plcStopped,
                  onSelected: cubit.setPlcStopped,
                ),
            ],
          ),
        ),
        _Header('Tags'),
        for (final t in state.tags) _TagTile(tag: t, stale: state.isStale(t), now: state.now),
        _Header('Alarms (${state.alarms.length})'),
        if (state.alarms.isEmpty) const ListTile(title: Text('No active alarms')),
        for (final a in state.alarms)
          _AlarmTile(alarm: a, canAck: state.role == UserRole.operator),
      ],
    );
  }
}

class _Header extends StatelessWidget {
  const _Header(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
        child: Text(text, style: Theme.of(context).textTheme.titleMedium),
      );
}

String _age(DateTime now, DateTime t) {
  final s = now.difference(t).inSeconds;
  if (s < 60) return '${s}s ago';
  return '${s ~/ 60} min ago';
}

class _TagTile extends StatelessWidget {
  const _TagTile({required this.tag, required this.stale, required this.now});
  final TagValue tag;
  final bool stale;
  final DateTime now;

  @override
  Widget build(BuildContext context) {
    // "Stays grey" honesty: an old value is shown greyed, never as live.
    final grey = Theme.of(context).disabledColor;
    final quality = stale ? 'STALE' : tag.quality.name.toUpperCase();
    return ListTile(
      title: Text(tag.name, style: stale ? TextStyle(color: grey) : null),
      subtitle: Text('Quality: $quality · ${_age(now, tag.timestamp)}',
          style: stale ? TextStyle(color: grey) : null),
      trailing: Text(
        tag.displayValue,
        style: Theme.of(context).textTheme.titleMedium?.copyWith(
              color: stale ? grey : null,
              decoration: stale ? TextDecoration.lineThrough : null,
            ),
      ),
    );
  }
}

class _AlarmTile extends StatelessWidget {
  const _AlarmTile({required this.alarm, required this.canAck});
  final Alarm alarm;
  final bool canAck;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final color = switch (alarm.priority) {
      AlarmPriority.critical => scheme.error,
      AlarmPriority.high => Colors.deepOrange,
      AlarmPriority.medium => Colors.amber.shade800,
      AlarmPriority.low => scheme.outline,
    };
    final button = FilledButton.tonal(
      onPressed: canAck && alarm.needsAck
          ? () => context.read<MonitorCubit>().acknowledge(alarm.id)
          : null,
      child: const Text('Ack'),
    );
    return ListTile(
      leading: Icon(Icons.warning_amber, color: color),
      title: Text(alarm.message),
      subtitle: Text('${alarm.priority.name.toUpperCase()} · ${alarm.stateLabel}'),
      isThreeLine: false,
      trailing: canAck
          ? button
          // Disabled button + tooltip explains WHY (RBAC), not just "greyed".
          : Tooltip(message: 'Requires OPERATOR role (server returns 403)', child: button),
    );
  }
}
