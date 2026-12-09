import 'dart:async';

import 'package:connectivity_plus/connectivity_plus.dart';

import '../domain/connectivity_source.dart';

/// Real implementation backed by connectivity_plus.
class ConnectivityPlusSource implements ConnectivitySource {
  ConnectivityPlusSource([Connectivity? connectivity])
      : _connectivity = connectivity ?? Connectivity();

  final Connectivity _connectivity;
  bool _online = true;

  static bool _isOnline(List<ConnectivityResult> r) =>
      r.any((c) => c != ConnectivityResult.none);

  @override
  bool get isOnline => _online;

  @override
  Stream<bool> get onlineChanges => _connectivity.onConnectivityChanged
      .map(_isOnline)
      .map((v) => _online = v)
      .distinct();

  @override
  Future<bool> refresh() async =>
      _online = _isOnline(await _connectivity.checkConnectivity());
}

/// Test/demo double: you decide when the network is "up".
class FakeConnectivity implements ConnectivitySource, OfflineSimulator {
  FakeConnectivity({bool online = true}) : _online = online; // ignore: prefer_initializing_formals

  bool _online;
  final _changes = StreamController<bool>.broadcast();

  void setOnline(bool online) {
    if (online == _online) return;
    _online = online;
    _changes.add(online);
  }

  @override
  bool get isOnline => _online;
  @override
  Stream<bool> get onlineChanges => _changes.stream;
  @override
  Future<bool> refresh() async => _online;
  @override
  bool get simulatingOffline => !_online;
  @override
  void setSimulatedOffline(bool offline) => setOnline(!offline);
}

/// Used by the app: real connectivity, plus the "Simulate offline" switch
/// so the trainer can demo offline behaviour without pulling cables.
class DemoConnectivity implements ConnectivitySource, OfflineSimulator {
  DemoConnectivity(this._real) {
    _sub = _real.onlineChanges.listen((_) => _emit());
  }

  final ConnectivitySource _real;
  late final StreamSubscription<bool> _sub;
  final _changes = StreamController<bool>.broadcast();
  bool _simulatedOffline = false;
  bool? _last;

  void _emit() {
    if (_last == isOnline) return;
    _last = isOnline;
    _changes.add(isOnline);
  }

  @override
  bool get isOnline => !_simulatedOffline && _real.isOnline;
  @override
  Stream<bool> get onlineChanges => _changes.stream;
  @override
  Future<bool> refresh() async {
    await _real.refresh();
    _emit();
    return isOnline;
  }

  @override
  bool get simulatingOffline => _simulatedOffline;
  @override
  void setSimulatedOffline(bool offline) {
    _simulatedOffline = offline;
    _emit();
  }

  Future<void> dispose() async {
    await _sub.cancel();
    await _changes.close();
  }
}
