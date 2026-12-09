import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:service_lab/features/assistant/domain/assistant_answer.dart';

void main() {
  group('AssistantAnswer.fromJson schema validation', () {
    test('accepts a well-formed answer', () {
      final a = AssistantAnswer.fromJson(jsonDecode('''
        {"answer": "Go to the district office.", "serviceIds": ["birth-certificate"],
         "confidence": 0.92, "needsHuman": false}'''));
      expect(a.serviceIds, ['birth-certificate']);
      expect(a.confidence, 0.92);
      expect(a.needsHuman, isFalse);
    });

    final badJsons = {
      'missing "answer"':
          '{"serviceIds": [], "confidence": 0.5, "needsHuman": false}',
      'confidence is a string':
          '{"answer": "x", "serviceIds": [], "confidence": "high", "needsHuman": false}',
      'serviceIds contains a number':
          '{"answer": "x", "serviceIds": [42], "confidence": 0.5, "needsHuman": false}',
      'confidence out of range':
          '{"answer": "x", "serviceIds": [], "confidence": 1.7, "needsHuman": false}',
      'root is a list': '[1, 2, 3]',
    };

    badJsons.forEach((name, json) {
      test('rejects: $name', () {
        expect(() => AssistantAnswer.fromJson(jsonDecode(json)),
            throwsA(isA<SchemaException>()));
      });
    });
  });
}
