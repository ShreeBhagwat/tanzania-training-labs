import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;

import '../../../core/auth.dart';
import '../domain/telemetry.dart';
import '../domain/telemetry_repository.dart';

/// Polls the backend for the latest values.
///
/// Polling vs push: polling every 5 s is simple, works through every proxy
/// and firewall, and recovers by itself after network drops — a good default
/// on patchy mobile links. Its cost is latency (up to 5 s) and some wasted
/// requests. WebSocket or Server-Sent Events (SSE) push changes instantly
/// with less traffic, but need reconnect/backoff logic, keep-alives, and
/// server support. Start with polling; move to SSE/WebSocket when you have
/// measured that latency matters.
class HttpTelemetryRepository implements TelemetryRepository {
  HttpTelemetryRepository({
    required this.baseUrl,
    required this.tokens,
    http.Client? client,
    this.interval = const Duration(seconds: 5),
  }) : _client = client ?? http.Client();

  final String baseUrl;
  final TokenProvider tokens;
  final http.Client _client;
  final Duration interval;

  Future<Map<String, String>> _headers() async {
    final token = await tokens.currentToken();
    return {
      'Accept': 'application/json',
      if (token != null) 'Authorization': 'Bearer $token',
    };
  }

  void _check(http.Response r) {
    if (r.statusCode == 401) throw const UnauthorizedException();
    if (r.statusCode == 403) throw const ForbiddenException();
    if (r.statusCode >= 300) throw ApiException(r.statusCode);
  }

  Future<TelemetrySnapshot> fetchOnce() async {
    final h = await _headers();
    final responses = await Future.wait([
      _client.get(Uri.parse('$baseUrl/api/tags/latest'), headers: h),
      _client.get(Uri.parse('$baseUrl/api/alarms?active=true'), headers: h),
    ]).timeout(const Duration(seconds: 10));
    responses.forEach(_check);
    final tags = (jsonDecode(responses[0].body) as List)
        .cast<Map<String, dynamic>>()
        .map(TagValue.fromJson)
        .toList();
    final alarms = (jsonDecode(responses[1].body) as List)
        .cast<Map<String, dynamic>>()
        .map(Alarm.fromJson)
        .toList();
    return TelemetrySnapshot(tags: tags, alarms: alarms);
  }

  @override
  Stream<TelemetrySnapshot> watch() {
    late final StreamController<TelemetrySnapshot> controller;
    Timer? timer;
    Future<void> poll() async {
      try {
        final snapshot = await fetchOnce();
        if (!controller.isClosed) controller.add(snapshot);
      } catch (e, st) {
        // Keep polling: the cubit shows the error and greys old values.
        if (!controller.isClosed) controller.addError(e, st);
      }
    }

    controller = StreamController<TelemetrySnapshot>(
      onListen: () {
        poll();
        timer = Timer.periodic(interval, (_) => poll());
      },
      onCancel: () => timer?.cancel(),
    );
    return controller.stream;
  }

  @override
  Future<void> acknowledge(String alarmId) async {
    final res = await _client
        .post(Uri.parse('$baseUrl/api/alarms/$alarmId/ack'), headers: await _headers())
        .timeout(const Duration(seconds: 10));
    _check(res); // the SERVER decides the role from the JWT: 401 / 403
  }
}
