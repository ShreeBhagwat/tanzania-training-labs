import 'package:equatable/equatable.dart';

/// Thrown when the backend/model returns JSON that does not match our schema.
/// Never "best-effort" a malformed AI response into the UI.
class SchemaException implements Exception {
  const SchemaException(this.message);
  final String message;
  @override
  String toString() => 'SchemaException: $message';
}

/// The structured answer contract between app and backend:
/// `{ "answer": str, "serviceIds": [str], "confidence": 0..1, "needsHuman": bool }`
class AssistantAnswer extends Equatable {
  const AssistantAnswer({
    required this.answer,
    required this.serviceIds,
    required this.confidence,
    required this.needsHuman,
  });

  /// Hand-written schema validation: every field must exist with the right
  /// type and range, otherwise we throw [SchemaException].
  factory AssistantAnswer.fromJson(Object? json) {
    if (json is! Map<String, dynamic>) {
      throw const SchemaException('root must be a JSON object');
    }
    final answer = json['answer'];
    if (answer is! String || answer.trim().isEmpty) {
      throw const SchemaException('"answer" must be a non-empty string');
    }
    final ids = json['serviceIds'];
    if (ids is! List || ids.any((e) => e is! String)) {
      throw const SchemaException('"serviceIds" must be a list of strings');
    }
    final confidence = json['confidence'];
    if (confidence is! num || confidence < 0 || confidence > 1) {
      throw const SchemaException('"confidence" must be a number 0..1');
    }
    final needsHuman = json['needsHuman'];
    if (needsHuman is! bool) {
      throw const SchemaException('"needsHuman" must be a boolean');
    }
    return AssistantAnswer(
      answer: answer,
      serviceIds: List<String>.unmodifiable(ids.cast<String>()),
      confidence: confidence.toDouble(),
      needsHuman: needsHuman,
    );
  }

  final String answer;
  final List<String> serviceIds;
  final double confidence;
  final bool needsHuman;

  AssistantAnswer copyWith({List<String>? serviceIds, bool? needsHuman}) =>
      AssistantAnswer(
        answer: answer,
        serviceIds: serviceIds ?? this.serviceIds,
        confidence: confidence,
        needsHuman: needsHuman ?? this.needsHuman,
      );

  Map<String, dynamic> toJson() => {
        'answer': answer,
        'serviceIds': serviceIds,
        'confidence': confidence,
        'needsHuman': needsHuman,
      };

  @override
  List<Object?> get props => [answer, serviceIds, confidence, needsHuman];
}
