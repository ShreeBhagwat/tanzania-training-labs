/// Build-time configuration read from `--dart-define`.
///
/// Example:
///   flutter run --dart-define=AI_MODE=http \
///               --dart-define=API_BASE_URL=http://10.0.2.2:8080
///
/// Values are compile-time constants: they are baked into the binary, so
/// NEVER put secrets (provider API keys, passwords) in a dart-define.
class AppConfig {
  const AppConfig({
    required this.aiMode,
    required this.dataMode,
    required this.apiBaseUrl,
  });

  factory AppConfig.fromEnvironment() {
    const baseUrl = String.fromEnvironment('API_BASE_URL');
    const ai = String.fromEnvironment('AI_MODE', defaultValue: 'mock');
    const data = String.fromEnvironment('DATA_MODE', defaultValue: 'mock');
    return AppConfig(
      apiBaseUrl: baseUrl,
      // Without a base URL "http" makes no sense, so fall back to mock.
      aiMode: (ai == 'http' && baseUrl.isNotEmpty) ? BackendMode.http : BackendMode.mock,
      dataMode: (data == 'http' && baseUrl.isNotEmpty) ? BackendMode.http : BackendMode.mock,
    );
  }

  final BackendMode aiMode;
  final BackendMode dataMode;
  final String apiBaseUrl;
}

enum BackendMode { mock, http }
