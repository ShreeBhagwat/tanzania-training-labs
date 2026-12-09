import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'app.dart';
import 'core/auth.dart';
import 'core/catalogue/catalogue_loader.dart';
import 'core/config.dart';
import 'core/login_token_provider.dart';
import 'features/assistant/data/http_ai_repository.dart';
import 'features/assistant/data/mock_ai_repository.dart';
import 'features/assistant/domain/ai_repository.dart';
import 'features/assistant/domain/answer_guard.dart';
import 'features/assistant/domain/ask_assistant.dart';
import 'features/assistant/presentation/chat_bloc.dart';
import 'features/monitor/data/http_telemetry_repository.dart';
import 'features/monitor/data/mock_telemetry_repository.dart';
import 'features/monitor/domain/telemetry_repository.dart';
import 'features/monitor/presentation/monitor_cubit.dart';
import 'features/offline/data/connectivity.dart';
import 'features/offline/data/outbox_repository.dart';
import 'features/offline/data/request_senders.dart';
import 'features/offline/data/sync_service.dart';
import 'features/offline/domain/request_sender.dart';
import 'features/offline/presentation/outbox_cubit.dart';

/// Composition root: the ONE place that decides mock vs http.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final config = AppConfig.fromEnvironment();
  final catalogue = await CatalogueLoader.loadFromAssets();
  final prefs = await SharedPreferences.getInstance();
  // --dart-define=API_USER=operator --dart-define=API_PASSWORD=operator123
  // logs in to backend_lab and renews the JWT itself; otherwise DEV_JWT is used.
  const apiUser = String.fromEnvironment('API_USER');
  final TokenProvider tokens = apiUser.isEmpty
      ? const DevTokenProvider()
      : LoginTokenProvider(
          baseUrl: config.apiBaseUrl,
          username: apiUser,
          password: const String.fromEnvironment('API_PASSWORD'),
        );
  final session = Session();

  final AiRepository ai = switch (config.aiMode) {
    BackendMode.mock => MockAiRepository(
        catalogue,
        latency: const Duration(milliseconds: 700), // feels like a network
      ),
    BackendMode.http => HttpAiRepository(baseUrl: config.apiBaseUrl, tokens: tokens),
  };

  final RequestSender sender = switch (config.dataMode) {
    BackendMode.mock => MockRequestSender(),
    BackendMode.http => HttpRequestSender(baseUrl: config.apiBaseUrl, tokens: tokens),
  };

  final TelemetryRepository telemetry = switch (config.dataMode) {
    BackendMode.mock => MockTelemetryRepository(session: session),
    BackendMode.http =>
      HttpTelemetryRepository(baseUrl: config.apiBaseUrl, tokens: tokens),
  };

  final connectivity = DemoConnectivity(ConnectivityPlusSource());
  await connectivity.refresh();
  final outbox = OutboxRepository(prefs);

  runApp(HudumaApp(
    catalogue: catalogue,
    aiModeLabel: config.aiMode.name,
    createChatBloc: () => ChatBloc(AskAssistant(
      repository: ai,
      guard: AnswerGuard(catalogue.ids),
    )),
    createOutboxCubit: () => OutboxCubit(
      repository: outbox,
      connectivity: connectivity,
      sync: SyncService(repository: outbox, connectivity: connectivity, sender: sender),
    ),
    createMonitorCubit: () =>
        MonitorCubit(repository: telemetry, session: session),
  ));
}
