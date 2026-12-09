import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:service_lab/features/offline/data/connectivity.dart';
import 'package:service_lab/features/offline/data/outbox_repository.dart';
import 'package:service_lab/features/offline/data/request_senders.dart';
import 'package:service_lab/features/offline/data/sync_service.dart';
import 'package:service_lab/features/offline/presentation/offline_page.dart';
import 'package:service_lab/features/offline/presentation/outbox_cubit.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../helpers.dart';

void main() {
  testWidgets('offline banner shows the pending count', (tester) async {
    SharedPreferences.setMockInitialValues({});
    // Real async work (storage) runs outside the fake test clock.
    final repo = (await tester.runAsync(() async {
      final r = OutboxRepository(await SharedPreferences.getInstance());
      for (var i = 0; i < 3; i++) {
        await r.enqueue({'serviceId': 'water-connection', 'serviceName': 'Water'});
      }
      return r;
    }))!;
    final net = FakeConnectivity(online: false);
    final cubit = OutboxCubit(
      repository: repo,
      connectivity: net,
      sync: SyncService(
          repository: repo, connectivity: net, sender: MockRequestSender()),
    );

    await tester.pumpWidget(MaterialApp(
      home: RepositoryProvider.value(
        value: loadTestCatalogue(),
        child: BlocProvider.value(value: cubit, child: const OfflinePage()),
      ),
    ));

    expect(find.text('Offline — 3 requests waiting to send'), findsOneWidget);
    expect(find.text('Simulate offline'), findsOneWidget);

    await tester.runAsync(cubit.close); // stops the retry timer
  });
}
