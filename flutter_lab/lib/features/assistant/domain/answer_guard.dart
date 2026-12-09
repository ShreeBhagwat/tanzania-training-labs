import 'assistant_answer.dart';

/// Checks an AI answer against facts we hold locally.
class AnswerGuard {
  const AnswerGuard(this.knownServiceIds, {this.minConfidence = 0.6});

  final Set<String> knownServiceIds;

  /// Below this, we show "Talk to a human".
  final double minConfidence;

  /// Hallucination filter: drop any serviceId the catalogue does not know.
  /// If the model cited services and ALL were invented, we cannot trust the
  /// answer, so it becomes needsHuman = true.
  AssistantAnswer filterHallucinations(AssistantAnswer a) {
    final valid = a.serviceIds.where(knownServiceIds.contains).toList();
    final allInvalid = a.serviceIds.isNotEmpty && valid.isEmpty;
    return a.copyWith(
      serviceIds: valid,
      needsHuman: a.needsHuman || allInvalid,
    );
  }

  bool shouldEscalate(AssistantAnswer a) =>
      a.needsHuman || a.confidence < minConfidence;
}
