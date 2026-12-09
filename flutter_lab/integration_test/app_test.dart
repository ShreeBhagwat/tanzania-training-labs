// Skeleton end-to-end test. Run on a device/emulator with:
//   flutter test integration_test/app_test.dart
// It drives the REAL app (mock backends by default), so it works offline.

import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:service_lab/main.dart' as app;

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('app starts on the Assistant tab and can switch tabs',
      (tester) async {
    await app.main();
    await tester.pumpAndSettle();

    expect(find.text('Smart Service Assistant'), findsOneWidget);

    await tester.tap(find.text('Offline'));
    await tester.pumpAndSettle();
    expect(find.text('Simulate offline'), findsOneWidget);

    // TODO(trainee): Toggle "Simulate offline", submit a service request,
    // check the banner says "Offline — 1 request waiting to send", toggle
    // back online and wait for "All sent".
  });
}
