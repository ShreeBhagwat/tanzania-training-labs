import 'package:flutter/foundation.dart';

/// Roles used to demonstrate RBAC (role-based access control).
///
/// 401 Unauthorized = "we don't know who you are" (missing/expired token).
/// 403 Forbidden    = "we know who you are, but you may not do this".
enum UserRole { viewer, operator }

/// Holds the signed-in user's role. In a real app the role comes from the
/// claims inside the JWT issued by YOUR backend after login. Hiding a button
/// in the UI is only a hint — the server must still enforce the role.
class Session extends ValueNotifier<UserRole> {
  Session([super.role = UserRole.viewer]);

  UserRole get role => value;
  set role(UserRole r) => value = r;
}

/// Supplies the user's short-lived JWT for `Authorization: Bearer ...`.
abstract interface class TokenProvider {
  Future<String?> currentToken();
}

/// Demo-only provider. A real app gets the token from a login flow and keeps
/// it in secure storage (Keychain / Keystore), refreshing it when it expires.
class DevTokenProvider implements TokenProvider {
  const DevTokenProvider();

  @override
  Future<String?> currentToken() async {
    const token = String.fromEnvironment('DEV_JWT');
    return token.isEmpty ? null : token;
  }
}

/// Thrown by HTTP repositories so the UI can tell 401 from 403.
class UnauthorizedException implements Exception {
  const UnauthorizedException([this.message = 'Please sign in again (401).']);
  final String message;
  @override
  String toString() => message;
}

class ForbiddenException implements Exception {
  const ForbiddenException([this.message = 'Your role may not do this (403).']);
  final String message;
  @override
  String toString() => message;
}

/// Any other non-2xx response.
class ApiException implements Exception {
  const ApiException(this.statusCode, [this.message = '']);
  final int statusCode;
  final String message;
  @override
  String toString() => 'API error $statusCode $message'.trim();
}
