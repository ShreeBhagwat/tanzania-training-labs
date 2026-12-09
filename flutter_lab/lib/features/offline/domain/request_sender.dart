import 'outbox_item.dart';

/// Delivers one outbox item to the backend. Throws on any failure.
abstract interface class RequestSender {
  Future<void> send(OutboxItem item);
}
