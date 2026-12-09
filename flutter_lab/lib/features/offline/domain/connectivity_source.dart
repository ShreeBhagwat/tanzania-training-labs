/// Abstraction over "are we online?" so we can fake it in tests and demos.
///
/// Honesty note: connectivity_plus only knows if Wi-Fi/mobile data is ON,
/// not whether the internet actually works (captive portals, no airtime,
/// dead tower). The real proof is a successful request; SyncService treats
/// a failed send as "still offline" and backs off.
abstract interface class ConnectivitySource {
  bool get isOnline;
  Stream<bool> get onlineChanges;
  Future<bool> refresh();
}

/// Implemented by sources that let the trainer force "offline" on purpose.
abstract interface class OfflineSimulator {
  bool get simulatingOffline;
  void setSimulatedOffline(bool offline);
}
