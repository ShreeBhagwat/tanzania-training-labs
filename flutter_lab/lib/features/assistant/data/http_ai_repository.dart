import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/auth.dart';
import '../domain/ai_repository.dart';
import '../domain/assistant_answer.dart';

/// Talks to OUR backend, which talks to the AI provider.
///
/// SECURITY: The app NEVER contains an AI provider API key. Anything shipped
/// in an APK/IPA/web bundle can be extracted in minutes (even with
/// --obfuscate). A leaked provider key lets anyone run up your bill and
/// bypass your rules. Instead the app sends the user's short-lived JWT; the
/// backend checks it, applies rate limits, adds the system prompt, calls the
/// provider with a key kept in a server-side secret store, and validates the
/// JSON before returning it.
class HttpAiRepository implements AiRepository {
  HttpAiRepository({
    required this.baseUrl,
    required this.tokens,
    http.Client? client,
    this.timeout = const Duration(seconds: 20),
  }) : _client = client ?? http.Client();

  final String baseUrl;
  final TokenProvider tokens;
  final http.Client _client;
  final Duration timeout;

  @override
  Future<AssistantAnswer> ask(String question) async {
    final token = await tokens.currentToken();
    final response = await _client
        .post(
          Uri.parse('$baseUrl/api/assistant/ask'),
          headers: {
            'Content-Type': 'application/json',
            if (token != null) 'Authorization': 'Bearer $token',
          },
          body: jsonEncode({'question': question}),
        )
        .timeout(timeout);

    switch (response.statusCode) {
      case 200:
        return AssistantAnswer.fromJson(jsonDecode(response.body));
      case 401:
        throw const UnauthorizedException();
      case 403:
        throw const ForbiddenException();
      default:
        throw ApiException(response.statusCode);
    }
  }
}
