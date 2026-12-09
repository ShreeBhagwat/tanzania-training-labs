import 'package:flutter_test/flutter_test.dart';
import 'package:service_lab/features/offline/data/connectivity.dart';
import 'package:service_lab/features/offline/data/outbox_repository.dart';
import 'package:service_lab/features/offline/data/sync_service.dart';
import 'package:service_lab/features/offline/domain/outbox_item.dart';
import 'package:service_lab/features/offline/domain/request_sender.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Records what was sent; fails the first [failTimes] calls.
class FakeSender implements RequestSender {
  FakeSender({this.failTimes = 0});
  int failTimes;
  final List<String> sentKeys = [];
  int calls = 0;

  @override
  Future<void> send(OutboxItem item) async {
    calls++;
    if (failTimes > 0) {
      failTimes--;
      throw Exception('HTTP 503');
    }
    sentKeys.add(item.idempotencyKey);
  }
}

void main() {
  late OutboxRepository repo;
  late FakeConnectivity net;
  late FakeSender sender;
  late DateTime now;
  late SyncService sync;

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    now = DateTime(2026, 1, 1, 8);
    repo = OutboxRepository(await SharedPreferences.getInstance(), clock: () => now);
    net = FakeConnectivity(online: false);
    sender = FakeSender();
    sync = SyncService(
        repository: repo, connectivity: net, sender: sender, clock: () => now);
  });

  test('OutboxRepository persists items as JSON and reloads them', () async {
    final item = await repo.enqueue({'serviceId': 'water-connection'});
    final reloaded = OutboxRepository(await SharedPreferences.getInstance()).all();
    expect(reloaded.single.id, item.id);
    expect(reloaded.single.payload['serviceId'], 'water-connection');
    expect(reloaded.single.status, OutboxStatus.pending);
  });

  test('queues while offline, flushes when online', () async {
    await repo.enqueue({'n': 1});
    await repo.enqueue({'n': 2});

    final offline = await sync.flush();
    expect(offline.skipped, isTrue);
    expect(sender.calls, 0);
    expect(repo.all().where((i) => i.status == OutboxStatus.pending), hasLength(2));

    net.setOnline(true);
    final online = await sync.flush();
    expect(online.sent, 2);
    expect(repo.all().every((i) => i.status == OutboxStatus.sent), isTrue);
    // Every item carries its own idempotency key.
    expect(sender.sentKeys.toSet(), hasLength(2));
  });

  test('retries a failed send with exponential backoff', () async {
    net.setOnline(true);
    sender.failTimes = 1;
    await repo.enqueue({'n': 1});

    await sync.flush();
    var item = repo.all().single;
    expect(item.status, OutboxStatus.pending);
    expect(item.attempts, 1);
    expect(item.nextAttemptAt, now.add(const Duration(seconds: 2)));

    // Too early: backoff not over yet, sender is not called again.
    await sync.flush();
    expect(sender.calls, 1);

    now = now.add(const Duration(seconds: 3));
    await sync.flush();
    item = repo.all().single;
    expect(item.status, OutboxStatus.sent);
    expect(sender.calls, 2);
  });

  test('backoff doubles and is capped', () {
    expect(sync.backoffFor(1), const Duration(seconds: 2));
    expect(sync.backoffFor(2), const Duration(seconds: 4));
    expect(sync.backoffFor(3), const Duration(seconds: 8));
    expect(sync.backoffFor(20), const Duration(minutes: 5));
  });

  test('gives up after maxAttempts and marks the item failed', () async {
    net.setOnline(true);
    sender.failTimes = 100;
    final s = SyncService(
        repository: repo, connectivity: net, sender: sender,
        clock: () => now, maxAttempts: 3);
    await repo.enqueue({'n': 1});
    for (var i = 0; i < 3; i++) {
      await s.flush();
      now = now.add(const Duration(minutes: 10));
    }
    expect(repo.all().single.status, OutboxStatus.failed);
  });
}
