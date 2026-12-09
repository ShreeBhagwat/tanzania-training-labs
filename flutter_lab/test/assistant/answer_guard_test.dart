import 'package:flutter_test/flutter_test.dart';
import 'package:service_lab/features/assistant/domain/answer_guard.dart';
import 'package:service_lab/features/assistant/domain/assistant_answer.dart';

void main() {
  const guard = AnswerGuard({'birth-certificate', 'water-connection'});

  AssistantAnswer answer(List<String> ids, {double confidence = 0.9}) =>
      AssistantAnswer(
          answer: 'x', serviceIds: ids, confidence: confidence, needsHuman: false);

  group('hallucination filter', () {
    test('keeps known ids', () {
      final r = guard.filterHallucinations(answer(['birth-certificate']));
      expect(r.serviceIds, ['birth-certificate']);
      expect(r.needsHuman, isFalse);
    });

    test('drops unknown ids but keeps the valid ones', () {
      final r = guard.filterHallucinations(
          answer(['birth-certificate', 'moon-landing-permit']));
      expect(r.serviceIds, ['birth-certificate']);
      expect(r.needsHuman, isFalse);
    });

    test('ALL ids invented -> needsHuman', () {
      final r = guard.filterHallucinations(answer(['drone-permit', 'fake-id']));
      expect(r.serviceIds, isEmpty);
      expect(r.needsHuman, isTrue);
    });

    test('no ids at all is not a hallucination', () {
      final r = guard.filterHallucinations(answer([]));
      expect(r.needsHuman, isFalse);
    });
  });

  test('escalates below the confidence threshold', () {
    expect(guard.shouldEscalate(answer(['birth-certificate'], confidence: 0.59)), isTrue);
    expect(guard.shouldEscalate(answer(['birth-certificate'], confidence: 0.6)), isFalse);
  });
}
