part of 'chat_bloc.dart';

/// One bubble in the conversation.
class ChatMessage extends Equatable {
  const ChatMessage.user(this.text)
      : fromUser = true,
        serviceIds = const [];
  const ChatMessage.assistant(this.text, {this.serviceIds = const []})
      : fromUser = false;

  final String text;
  final bool fromUser;
  final List<String> serviceIds;

  @override
  List<Object?> get props => [text, fromUser, serviceIds];
}

/// Dart 3 `sealed`: the compiler knows every subclass, so a `switch` in the
/// UI that forgets one state is a compile error. That is the point.
// TODO(trainee): Add a new sealed state, e.g. `ChatRateLimited` (HTTP 429)
// with a `retryAfter` duration. Watch the compiler point at every switch
// that must now handle it.
sealed class ChatState extends Equatable {
  const ChatState(this.messages);
  final List<ChatMessage> messages;
  @override
  List<Object?> get props => [messages];
}

final class ChatIdle extends ChatState {
  const ChatIdle([super.messages = const []]);
}

final class ChatLoading extends ChatState {
  const ChatLoading(super.messages);
}

final class ChatAnswered extends ChatState {
  const ChatAnswered(super.messages, this.answer);
  final AssistantAnswer answer;
  @override
  List<Object?> get props => [messages, answer];
}

final class ChatNeedsHuman extends ChatState {
  const ChatNeedsHuman(super.messages, {required this.reason, this.answer});
  final EscalationReason reason;
  final AssistantAnswer? answer;
  @override
  List<Object?> get props => [messages, reason, answer];
}

final class ChatError extends ChatState {
  const ChatError(super.messages, this.error, {required this.lastQuestion});
  final String error;
  final String lastQuestion;
  @override
  List<Object?> get props => [messages, error, lastQuestion];
}
