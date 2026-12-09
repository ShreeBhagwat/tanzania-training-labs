part of 'chat_bloc.dart';

sealed class ChatEvent extends Equatable {
  const ChatEvent();
  @override
  List<Object?> get props => [];
}

/// The user pressed Send.
final class MessageSent extends ChatEvent {
  const MessageSent(this.text);
  final String text;
  @override
  List<Object?> get props => [text];
}

/// The user pressed Retry after an error.
final class RetryRequested extends ChatEvent {
  const RetryRequested();
}
