import 'dart:convert';

import 'package:http/http.dart' as http;

import 'auth.dart';

/// Training-lab token provider: logs in to backend_lab's POST /api/auth/login
/// and caches the JWT until shortly before it expires, then logs in again.
///
/// Credentials come from --dart-define=API_USER / API_PASSWORD so they are
/// never written in the source. These are the backend's TRAINING seed users
/// (viewer / operator / admin). A real app shows a login screen instead and
/// keeps the token in secure storage (Keychain / Keystore).
class LoginTokenProvider implements TokenProvider {
  LoginTokenProvider({
    required this.baseUrl,
    required this.username,
    required this.password,
    http.Client? client,
    DateTime Function()? now,
  })  : _client = client ?? http.Client(),
        _now = now ?? DateTime.now;

  final String baseUrl;
  final String username;
  final String password;
  final http.Client _client;
  final DateTime Function() _now;

  String? _token;
  DateTime _expiresAt = DateTime.fromMillisecondsSinceEpoch(0);

  @override
  Future<String?> currentToken() async {
    // Renew one minute early so a request never leaves with a dying token.
    if (_token != null && _now().isBefore(_expiresAt.subtract(const Duration(minutes: 1)))) {
      return _token;
    }
    final res = await _client
        .post(
          Uri.parse('$baseUrl/api/auth/login'),
          headers: {'Content-Type': 'application/json'},
          body: jsonEncode({'username': username, 'password': password}),
        )
        .timeout(const Duration(seconds: 10));
    if (res.statusCode == 401) throw const UnauthorizedException('Login failed: check API_USER / API_PASSWORD.');
    if (res.statusCode >= 300) throw ApiException(res.statusCode, 'login');
    final body = jsonDecode(res.body) as Map<String, dynamic>;
    _token = (body['accessToken'] ?? body['token']) as String;
    final expiresIn = (body['expiresIn'] ?? body['expiresInSeconds']) as num?;
    _expiresAt = _now().add(Duration(seconds: expiresIn?.toInt() ?? 3600));
    return _token;
  }
}
