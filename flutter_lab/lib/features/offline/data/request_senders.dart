import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/auth.dart';
import '../domain/outbox_item.dart';
import '../domain/request_sender.dart';

/// Demo sender: pretends the server accepted the request after a short wait.
class MockRequestSender implements RequestSender {
  MockRequestSender({this.latency = const Duration(milliseconds: 600)});
  final Duration latency;

  @override
  Future<void> send(OutboxItem item) => Future<void>.delayed(latency);
}

/// Real sender: `POST {baseUrl}/api/service-requests` with an Idempotency-Key.
class HttpRequestSender implements RequestSender {
  HttpRequestSender({
    required this.baseUrl,
    required this.tokens,
    http.Client? client,
  }) : _client = client ?? http.Client();

  final String baseUrl;
  final TokenProvider tokens;
  final http.Client _client;

  @override
  Future<void> send(OutboxItem item) async {
    final token = await tokens.currentToken();
    final res = await _client
        .post(
          Uri.parse('$baseUrl/api/service-requests'),
          headers: {
            'Content-Type': 'application/json',
            'Idempotency-Key': item.idempotencyKey,
            if (token != null) 'Authorization': 'Bearer $token',
          },
          body: jsonEncode(item.payload),
        )
        .timeout(const Duration(seconds: 15));
    if (res.statusCode == 401) throw const UnauthorizedException();
    if (res.statusCode == 403) throw const ForbiddenException();
    // 409 = server already has this idempotency key: treat as delivered.
    if (res.statusCode >= 300 && res.statusCode != 409) {
      throw ApiException(res.statusCode);
    }
  }
}
