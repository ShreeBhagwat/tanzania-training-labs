import 'package:equatable/equatable.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

import '../domain/ask_assistant.dart';
import '../domain/assistant_answer.dart';

part 'chat_event.dart';
part 'chat_state.dart';

class ChatBloc extends Bloc<ChatEvent, ChatState> {
  ChatBloc(this._ask) : super(const ChatIdle()) {
    on<MessageSent>(_onSent);
    on<RetryRequested>(_onRetry);
  }

  final AskAssistant _ask;

  Future<void> _onSent(MessageSent event, Emitter<ChatState> emit) async {
    final text = event.text.trim();
    // Ignore empty input and double-taps while a request is in flight.
    if (text.isEmpty || state is ChatLoading) return;
    await _askAndEmit(text, emit, addUserBubble: true);
  }

  Future<void> _onRetry(RetryRequested event, Emitter<ChatState> emit) async {
    final s = state;
    if (s is! ChatError) return;
    await _askAndEmit(s.lastQuestion, emit, addUserBubble: false);
  }

  Future<void> _askAndEmit(
    String question,
    Emitter<ChatState> emit, {
    required bool addUserBubble,
  }) async {
    // Show the user's text as typed (it never leaves the device unredacted;
    // AskAssistant redacts before sending).
    final history = [
      ...state.messages,
      if (addUserBubble) ChatMessage.user(question),
    ];
    emit(ChatLoading(history));
    try {
      final result = await _ask(question);
      final reply = ChatMessage.assistant(
        result.answer.answer,
        serviceIds: result.answer.serviceIds,
      );
      final messages = [...history, reply];
      emit(result.needsHuman
          ? ChatNeedsHuman(messages, reason: result.reason, answer: result.answer)
          : ChatAnswered(messages, result.answer));
    } catch (e) {
      emit(ChatError(history, _friendly(e), lastQuestion: question));
    }
  }

  String _friendly(Object e) => switch (e) {
        SchemaException() => 'The server sent an answer we could not trust.',
        _ => 'Could not reach the assistant. Check your connection and retry.',
      };
}
