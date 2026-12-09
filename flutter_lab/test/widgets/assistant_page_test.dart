import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:service_lab/features/assistant/domain/answer_guard.dart';
import 'package:service_lab/features/assistant/domain/ask_assistant.dart';
import 'package:service_lab/features/assistant/domain/assistant_answer.dart';
import 'package:service_lab/features/assistant/presentation/assistant_page.dart';
import 'package:service_lab/features/assistant/presentation/chat_bloc.dart';

import '../helpers.dart';

void main() {
  testWidgets('"Talk to a human" appears on low confidence (text scale 2.0)',
      (tester) async {
    final catalogue = loadTestCatalogue();
    final repo = StubAiRepository(
      answer: const AssistantAnswer(
          answer: 'Not sure, maybe the land office.',
          serviceIds: ['land-title'],
          confidence: 0.3,
          needsHuman: false),
    );

    await tester.pumpWidget(MaterialApp(
      home: MediaQuery(
        // Accessibility check: large text must not overflow.
        data: const MediaQueryData(textScaler: TextScaler.linear(2.0)),
        child: RepositoryProvider.value(
          value: catalogue,
          child: BlocProvider(
            create: (_) => ChatBloc(
                AskAssistant(repository: repo, guard: AnswerGuard(catalogue.ids))),
            child: const AssistantPage(),
          ),
        ),
      ),
    ));

    expect(find.textContaining('AI answers can be wrong'), findsOneWidget);
    expect(find.text('Talk to a human'), findsNothing);

    await tester.enterText(find.byType(TextField), 'Something unusual');
    await tester.tap(find.byTooltip('Send'));
    await tester.pumpAndSettle();

    expect(find.text('Talk to a human'), findsOneWidget);
    await tester.tap(find.text('Talk to a human'));
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsOneWidget);
  });
}
