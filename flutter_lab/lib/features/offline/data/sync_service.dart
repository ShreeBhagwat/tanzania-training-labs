import 'dart:math';

import '../domain/connectivity_source.dart';
import '../domain/outbox_item.dart';
import '../domain/request_sender.dart';
import 'outbox_repository.dart';

class SyncResult {
  const SyncResult({this.sent = 0, this.failed = 0, this.skipped = false});
  final int sent;
  final int failed;

  /// True when we did not even try (offline / already running).
  final bool skipped;
}

/// Flushes the outbox when online, with exponential backoff per item.
class SyncService {
  SyncService({
    required this.repository,
    required this.connectivity,
    required this.sender,
    DateTime Function()? clock,
    this.baseDelay = const Duration(seconds: 2),
    this.maxDelay = const Duration(minutes: 5),
    this.maxAttempts = 8,
  }) : _clock = clock ?? DateTime.now;

  final OutboxRepository repository;
  final ConnectivitySource connectivity;
  final RequestSender sender;
  final DateTime Function() _clock;
  final Duration baseDelay;
  final Duration maxDelay;
  final int maxAttempts;
  bool _running = false;

  /// 2s, 4s, 8s, 16s ... capped at [maxDelay]. Backoff stops thousands of
  /// phones hammering a server that has just come back up.
  // TODO(trainee): Add random "jitter" (e.g. ±20%) so phones that came back
  // online at the same moment do not all retry in the same second.
  Duration backoffFor(int attempts) {
    final ms = baseDelay.inMilliseconds * pow(2, max(0, attempts - 1));
    return Duration(milliseconds: min(ms.toInt(), maxDelay.inMilliseconds));
  }

  Future<SyncResult> flush() async {
    if (_running || !connectivity.isOnline) {
      return const SyncResult(skipped: true);
    }
    _running = true;
    var sent = 0, failed = 0;
    try {
      for (final item in repository.all()) {
        if (item.status != OutboxStatus.pending) continue;
        final due = item.nextAttemptAt;
        if (due != null && due.isAfter(_clock())) continue; // backing off
        if (!connectivity.isOnline) break; // lost network mid-flush

        try {
          await sender.send(item);
          await repository.update(item.copyWith(
            status: OutboxStatus.sent,
            attempts: item.attempts + 1,
          ));
          sent++;
        } catch (e) {
          final attempts = item.attempts + 1;
          final giveUp = attempts >= maxAttempts;
          await repository.update(item.copyWith(
            attempts: attempts,
            status: giveUp ? OutboxStatus.failed : OutboxStatus.pending,
            nextAttemptAt: _clock().add(backoffFor(attempts)),
            lastError: e.toString(),
          ));
          failed++;
        }
      }
    } finally {
      _running = false;
    }
    return SyncResult(sent: sent, failed: failed);
  }
}
