import 'dart:io';

import 'package:service_lab/core/catalogue/service_catalogue.dart';
import 'package:service_lab/features/assistant/domain/ai_repository.dart';
import 'package:service_lab/features/assistant/domain/assistant_answer.dart';

/// Reads the real bundled catalogue from disk (`flutter test` runs in the
/// project root), so tests check the same data the app ships with.
ServiceCatalogue loadTestCatalogue() =>
    ServiceCatalogue.parse(File('assets/catalogue.json').readAsStringSync());

/// Returns a fixed answer (or throws) and records what it was asked.
class StubAiRepository implements AiRepository {
  StubAiRepository({this.answer, this.error});
  final AssistantAnswer? answer;
  final Object? error;
  final List<String> questions = [];

  @override
  Future<AssistantAnswer> ask(String question) async {
    questions.add(question);
    if (error != null) throw error!;
    return answer!;
  }
}

/// Wraps another repository and records every question that reached it.
class SpyAiRepository implements AiRepository {
  SpyAiRepository(this.inner);
  final AiRepository inner;
  final List<String> questions = [];

  @override
  Future<AssistantAnswer> ask(String question) {
    questions.add(question);
    return inner.ask(question);
  }
}
