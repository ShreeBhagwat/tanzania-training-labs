import 'package:equatable/equatable.dart';

enum OutboxStatus { pending, sent, failed }

/// A request saved on the phone until the network lets us deliver it.
class OutboxItem extends Equatable {
  const OutboxItem({
    required this.id,
    required this.idempotencyKey,
    required this.payload,
    required this.createdAt,
    this.attempts = 0,
    this.status = OutboxStatus.pending,
    this.nextAttemptAt,
    this.lastError,
  });

  factory OutboxItem.fromJson(Map<String, dynamic> j) => OutboxItem(
        id: j['id'] as String,
        idempotencyKey: j['idempotencyKey'] as String,
        payload: Map<String, dynamic>.from(j['payload'] as Map),
        createdAt: DateTime.parse(j['createdAt'] as String),
        attempts: j['attempts'] as int? ?? 0,
        status: OutboxStatus.values.byName(j['status'] as String? ?? 'pending'),
        nextAttemptAt: j['nextAttemptAt'] == null
            ? null
            : DateTime.parse(j['nextAttemptAt'] as String),
        lastError: j['lastError'] as String?,
      );

  final String id;

  /// Sent as the `Idempotency-Key` header. If the phone sends the same
  /// request twice (timeout, then retry), the server sees the same key and
  /// creates only ONE service request.
  final String idempotencyKey;
  final Map<String, dynamic> payload;
  final DateTime createdAt;
  final int attempts;
  final OutboxStatus status;

  /// Exponential backoff: do not retry before this time.
  final DateTime? nextAttemptAt;
  final String? lastError;

  OutboxItem copyWith({
    int? attempts,
    OutboxStatus? status,
    DateTime? nextAttemptAt,
    String? lastError,
  }) =>
      OutboxItem(
        id: id,
        idempotencyKey: idempotencyKey,
        payload: payload,
        createdAt: createdAt,
        attempts: attempts ?? this.attempts,
        status: status ?? this.status,
        nextAttemptAt: nextAttemptAt ?? this.nextAttemptAt,
        lastError: lastError ?? this.lastError,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'idempotencyKey': idempotencyKey,
        'payload': payload,
        'createdAt': createdAt.toIso8601String(),
        'attempts': attempts,
        'status': status.name,
        'nextAttemptAt': nextAttemptAt?.toIso8601String(),
        'lastError': lastError,
      };

  @override
  List<Object?> get props =>
      [id, idempotencyKey, payload, createdAt, attempts, status, nextAttemptAt, lastError];
}
