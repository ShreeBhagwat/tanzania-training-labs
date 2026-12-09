import '../../../core/catalogue/service_catalogue.dart';
import '../../../core/catalogue/service_item.dart';
import '../domain/ai_repository.dart';
import '../domain/assistant_answer.dart';

/// Fully offline, deterministic "AI" that keyword-matches the local catalogue.
/// Perfect for training rooms with no internet, and for repeatable tests.
class MockAiRepository implements AiRepository {
  MockAiRepository(this.catalogue, {this.latency = Duration.zero});

  final ServiceCatalogue catalogue;
  final Duration latency;

  static final _wordSplit = RegExp(r'[^a-z0-9]+');

  @override
  Future<AssistantAnswer> ask(String question) async {
    if (latency > Duration.zero) await Future<void>.delayed(latency);
    // Build JSON and parse it with the SAME validator as the real backend,
    // so the mock exercises the schema path too.
    return AssistantAnswer.fromJson(_answerJson(question));
  }

  Map<String, dynamic> _answerJson(String question) {
    final q = question.toLowerCase();
    final words = q.split(_wordSplit).where((w) => w.isNotEmpty).toSet();

    // Deliberate hallucination, for the demo: the "model" invents a service
    // that is not in the catalogue. AnswerGuard must catch it.
    if (words.contains('drone')) {
      return {
        'answer': 'Apply for a drone flying permit at the Drone Office.',
        'serviceIds': ['drone-permit'],
        'confidence': 0.82,
        'needsHuman': false,
      };
    }

    ServiceItem? best;
    var bestScore = 0;
    for (final s in catalogue.items) {
      final score = _score(s, q, words);
      if (score > bestScore) {
        best = s;
        bestScore = score;
      }
    }

    if (best == null) {
      // Deliberate LOW-confidence answer for unknown questions.
      return {
        'answer': "I'm not sure which service you need. "
            'Try naming the document, e.g. "birth certificate".',
        'serviceIds': <String>[],
        'confidence': 0.3,
        'needsHuman': false,
      };
    }

    final docs = best.documents.isEmpty
        ? ''
        : ' Bring: ${best.documents.join(', ')}.';
    return {
      'answer': '${best.name} (${best.nameSw}): ${best.description}$docs',
      'serviceIds': [best.id],
      // More matching keywords -> more confident.
      'confidence': bestScore >= 2 ? 0.9 : 0.7,
      'needsHuman': false,
    };
  }

  // TODO(trainee): "Nimepoteza kitambulisho changu" (I lost my ID) should
  // match national-id, but only "kitambulisho" hits (confidence 0.7). Add a Swahili
  // keyword such as "nimepoteza" (lost) to assets/catalogue.json so it
  // scores 0.9, then add the sentence as a golden question.
  int _score(ServiceItem s, String q, Set<String> words) {
    var score = 0;
    for (final k in s.keywords) {
      final kw = k.toLowerCase();
      final hit = kw.contains(' ')
          ? q.contains(kw)
          : words.contains(kw) || words.contains('${kw}s');
      if (hit) score++;
    }
    return score;
  }
}
