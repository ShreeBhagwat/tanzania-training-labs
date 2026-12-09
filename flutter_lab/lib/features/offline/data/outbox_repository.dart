import 'dart:convert';
import 'dart:math';

import 'package:shared_preferences/shared_preferences.dart';

import '../domain/outbox_item.dart';

/// Persists the outbox as one JSON string in shared_preferences.
/// Small, dependency-light, survives app restarts. For thousands of items
/// you would switch to SQLite (sqflite/drift) — the interface stays the same.
class OutboxRepository {
  OutboxRepository(this._prefs, {DateTime Function()? clock, Random? random})
      : _clock = clock ?? DateTime.now,
        _random = random ?? Random.secure();

  static const storageKey = 'outbox.v1';

  final SharedPreferences _prefs;
  final DateTime Function() _clock;
  final Random _random;

  List<OutboxItem> all() {
    final raw = _prefs.getString(storageKey);
    if (raw == null) return [];
    final list = (jsonDecode(raw) as List).cast<Map<String, dynamic>>();
    return list.map(OutboxItem.fromJson).toList();
  }

  Future<void> _saveAll(List<OutboxItem> items) => _prefs.setString(
      storageKey, jsonEncode(items.map((e) => e.toJson()).toList()));

  /// Saves a new request locally FIRST. The UI can say "Saved" immediately,
  /// whether or not we are online.
  Future<OutboxItem> enqueue(Map<String, dynamic> payload) async {
    final now = _clock();
    final item = OutboxItem(
      id: 'req-${now.millisecondsSinceEpoch}-${_randomKey().substring(0, 6)}',
      idempotencyKey: _randomKey(),
      payload: payload,
      createdAt: now,
    );
    await _saveAll([...all(), item]);
    return item;
  }

  Future<void> update(OutboxItem item) async {
    await _saveAll([for (final i in all()) i.id == item.id ? item : i]);
  }

  /// Housekeeping: remove delivered items.
  Future<void> clearSent() async {
    await _saveAll(all().where((i) => i.status != OutboxStatus.sent).toList());
  }

  String _randomKey() => List.generate(
          16, (_) => _random.nextInt(256).toRadixString(16).padLeft(2, '0'))
      .join();
}
