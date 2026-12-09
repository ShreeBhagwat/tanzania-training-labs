import 'ai_repository.dart';
import 'answer_guard.dart';
import 'assistant_answer.dart';
import 'input_sanitizer.dart';

enum EscalationReason { none, injection, lowConfidence, modelRequested, hallucination }

/// Everything the UI needs after one question went through the guards.
class GuardedAnswer {
  const GuardedAnswer({
    required this.sentQuestion,
    required this.answer,
    required this.reason,
    this.redactions = 0,
  });

  /// What actually left the device (after redaction).
  final String sentQuestion;
  final AssistantAnswer answer;
  final EscalationReason reason;
  final int redactions;

  bool get needsHuman => reason != EscalationReason.none;
}

/// Use case: sanitize -> ask -> validate -> filter -> decide.
/// Pure Dart, so it is easy to test (see test/golden_questions_test.dart).
class AskAssistant {
  AskAssistant({
    required this.repository,
    required this.guard,
    this.sanitizer = const InputSanitizer(),
  });

  final AiRepository repository;
  final AnswerGuard guard;
  final InputSanitizer sanitizer;

  Future<GuardedAnswer> call(String rawQuestion) async {
    final input = sanitizer.sanitize(rawQuestion);

    // Flagged input never reaches the model: go straight to a human.
    if (input.injectionSuspected) {
      return GuardedAnswer(
        sentQuestion: input.text,
        redactions: input.redactions,
        reason: EscalationReason.injection,
        answer: const AssistantAnswer(
          answer: 'I can only help with public service questions. '
              'A staff member can help you with this request.',
          serviceIds: [],
          confidence: 0,
          needsHuman: true,
        ),
      );
    }

    final raw = await repository.ask(input.text); // may throw
    final filtered = guard.filterHallucinations(raw);

    final reason = switch (filtered) {
      _ when raw.serviceIds.isNotEmpty && filtered.serviceIds.isEmpty =>
        EscalationReason.hallucination,
      AssistantAnswer(needsHuman: true) => EscalationReason.modelRequested,
      _ when filtered.confidence < guard.minConfidence =>
        EscalationReason.lowConfidence,
      _ => EscalationReason.none,
    };

    return GuardedAnswer(
      sentQuestion: input.text,
      redactions: input.redactions,
      answer: filtered,
      reason: reason,
    );
  }
}
