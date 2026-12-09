import 'assistant_answer.dart';

/// Where answers come from. The UI/bloc never knows whether it is talking
/// to the offline mock or to the real backend.
abstract interface class AiRepository {
  /// [question] has ALREADY been sanitized (see InputSanitizer).
  Future<AssistantAnswer> ask(String question);
}
