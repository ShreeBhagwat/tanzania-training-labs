import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:material_ui/material_ui.dart';

import 'core/catalogue/service_catalogue.dart';
import 'features/assistant/presentation/assistant_page.dart';
import 'features/assistant/presentation/chat_bloc.dart';
import 'features/monitor/presentation/monitor_cubit.dart';
import 'features/monitor/presentation/monitor_page.dart';
import 'features/offline/presentation/offline_page.dart';
import 'features/offline/presentation/outbox_cubit.dart';

/// Root widget. All dependencies are passed in as factories, so tests and
/// the integration test can swap any of them.
class HudumaApp extends StatelessWidget {
  const HudumaApp({
    super.key,
    required this.catalogue,
    required this.createChatBloc,
    required this.createOutboxCubit,
    required this.createMonitorCubit,
    this.aiModeLabel = 'mock',
  });

  final ServiceCatalogue catalogue;
  final ChatBloc Function() createChatBloc;
  final OutboxCubit Function() createOutboxCubit;
  final MonitorCubit Function() createMonitorCubit;
  final String aiModeLabel;

  @override
  Widget build(BuildContext context) {
    return RepositoryProvider.value(
      value: catalogue,
      child: MultiBlocProvider(
        providers: [
          BlocProvider(create: (_) => createChatBloc()),
          BlocProvider(create: (_) => createOutboxCubit()),
          // lazy (default): polling starts only when the Monitor tab opens.
          BlocProvider(create: (_) => createMonitorCubit()),
        ],
        child: MaterialApp(
          title: 'Huduma Lab',
          debugShowCheckedModeBanner: false,
          theme: ThemeData(
            colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF1E7D5A)),
          ),
          home: HomeShell(aiModeLabel: aiModeLabel),
        ),
      ),
    );
  }
}

class HomeShell extends StatefulWidget {
  const HomeShell({super.key, this.aiModeLabel = 'mock'});
  final String aiModeLabel;

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _index = 0;

  @override
  Widget build(BuildContext context) {
    // Only the visible tab is built; bloc state survives because the blocs
    // live above MaterialApp.
    final page = switch (_index) {
      0 => AssistantPage(modeLabel: widget.aiModeLabel),
      1 => const OfflinePage(),
      _ => const MonitorPage(),
    };
    return Scaffold(
      body: page,
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: (i) => setState(() => _index = i),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.chat_outlined), label: 'Assistant'),
          NavigationDestination(icon: Icon(Icons.cloud_off_outlined), label: 'Offline'),
          NavigationDestination(icon: Icon(Icons.monitor_heart_outlined), label: 'Monitor'),
        ],
      ),
    );
  }
}
