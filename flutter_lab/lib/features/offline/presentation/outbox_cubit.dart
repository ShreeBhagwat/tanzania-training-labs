import 'dart:async';

import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../data/outbox_repository.dart';
import '../data/sync_service.dart';
import '../domain/connectivity_source.dart';
import '../domain/outbox_item.dart';

class OutboxState extends Equatable {
  const OutboxState({
    this.items = const [],
    this.online = true,
    this.syncing = false,
    this.simulatingOffline = false,
  });

  final List<OutboxItem> items;
  final bool online;
  final bool syncing;
  final bool simulatingOffline;

  int get pendingCount =>
      items.where((i) => i.status == OutboxStatus.pending).length;
  int get failedCount =>
      items.where((i) => i.status == OutboxStatus.failed).length;

  /// The honest banner. Never say "sent" until the server said OK.
  String get bannerText {
    final n = pendingCount;
    final waiting = '$n ${n == 1 ? 'request' : 'requests'} waiting to send';
    if (!online) {
      return n == 0
          ? 'Offline — new requests will be saved on this phone'
          : 'Offline — $waiting';
    }
    if (syncing) return 'Back online — sending…';
    if (n > 0) return 'Online — $waiting (retrying soon)';
    if (failedCount > 0) return '$failedCount failed — please contact the office';
    return 'All sent';
  }

  OutboxState copyWith({
    List<OutboxItem>? items,
    bool? online,
    bool? syncing,
    bool? simulatingOffline,
  }) =>
      OutboxState(
        items: items ?? this.items,
        online: online ?? this.online,
        syncing: syncing ?? this.syncing,
        simulatingOffline: simulatingOffline ?? this.simulatingOffline,
      );

  @override
  List<Object?> get props => [items, online, syncing, simulatingOffline];
}

class OutboxCubit extends Cubit<OutboxState> {
  OutboxCubit({
    required this.repository,
    required this.sync,
    required this.connectivity,
    this.retryEvery = const Duration(seconds: 5),
  }) : super(const OutboxState()) {
    _sub = connectivity.onlineChanges.listen((online) {
      _refresh();
      if (online) syncNow(); // came back online -> flush immediately
    });
    // Retry timer so items waiting on backoff eventually go out.
    _timer = Timer.periodic(retryEvery, (_) {
      if (state.pendingCount > 0) syncNow();
    });
    _refresh();
  }

  final OutboxRepository repository;
  final SyncService sync;
  final ConnectivitySource connectivity;
  final Duration retryEvery;
  late final StreamSubscription<bool> _sub;
  late final Timer _timer;

  bool get canSimulateOffline => connectivity is OfflineSimulator;

  void _refresh({bool? syncing}) {
    if (isClosed) return;
    final sim = switch (connectivity) {
      final OfflineSimulator s => s,
      _ => null,
    };
    emit(state.copyWith(
      items: repository.all(),
      online: connectivity.isOnline,
      syncing: syncing,
      simulatingOffline: sim?.simulatingOffline ?? false,
    ));
  }

  Future<void> submit(Map<String, dynamic> payload) async {
    await repository.enqueue(payload); // saved locally first, always
    _refresh();
    await syncNow();
  }

  Future<void> syncNow() async {
    if (!connectivity.isOnline || state.syncing) return;
    _refresh(syncing: true);
    await sync.flush();
    _refresh(syncing: false);
  }

  void setSimulatedOffline(bool offline) {
    if (connectivity case final OfflineSimulator sim) {
      sim.setSimulatedOffline(offline);
    }
    _refresh();
  }

  Future<void> clearSent() async {
    await repository.clearSent();
    _refresh();
  }

  @override
  Future<void> close() async {
    await _sub.cancel();
    _timer.cancel();
    return super.close();
  }
}
