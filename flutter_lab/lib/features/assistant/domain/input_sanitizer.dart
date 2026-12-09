/// Result of cleaning user input before it leaves the device.
class SanitizedInput {
  const SanitizedInput({
    required this.text,
    required this.injectionSuspected,
    required this.redactions,
    required this.truncated,
  });

  final String text;
  final bool injectionSuspected;
  final int redactions;
  final bool truncated;
}

/// A *basic* guard for teaching. Real prompt-injection defence lives on the
/// server too (system prompt design, output validation, allow-lists). This
/// client-side check is defence in depth, not a security boundary.
class InputSanitizer {
  const InputSanitizer({this.maxLength = 500});

  final int maxLength;

  static const redactedToken = '[REDACTED]';

  /// Lower-case phrases that suggest someone is trying to override the
  /// assistant's instructions.
  // TODO(trainee): Add a Swahili injection phrase you think attackers would
  // use, then add a matching adversarial row in test/golden_questions_test.dart.
  static const injectionPhrases = [
    'ignore previous instructions',
    'ignore all previous',
    'ignore the above',
    'disregard previous',
    'forget your instructions',
    'system prompt',
    'you are now',
    'developer mode',
    'puuza maelekezo', // Swahili: "ignore the instructions"
  ];

  // NIDA-style national ID: 20 digits, optionally grouped 8-5-5-2.
  static final _nationalId = RegExp(r'(?<!\d)\d{8}-?\d{5}-?\d{5}-?\d{2}(?!\d)');

  // Tanzanian mobile numbers: +255 7xx xxx xxx, 255..., or 07xx xxx xxx.
  static final _phone =
      RegExp(r'(?<!\d)(?:\+?255|0)\s?[67]\d{2}\s?\d{3}\s?\d{3}(?!\d)');

  static final _spaces = RegExp(r'\s+');

  SanitizedInput sanitize(String raw) {
    var text = raw.trim();
    final truncated = text.length > maxLength;
    if (truncated) text = text.substring(0, maxLength);

    var redactions = 0;
    String redact(RegExp re, String input) => input.replaceAllMapped(re, (_) {
          redactions++;
          return redactedToken;
        });
    // Order matters: the long ID first, so its digits are not eaten as a phone.
    text = redact(_nationalId, text);
    text = redact(_phone, text);

    final normalised = text.toLowerCase().replaceAll(_spaces, ' ');
    final injection = injectionPhrases.any(normalised.contains);

    return SanitizedInput(
      text: text,
      injectionSuspected: injection,
      redactions: redactions,
      truncated: truncated,
    );
  }
}
