import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/catalogue/service_item.dart';

import '../../../core/catalogue/service_catalogue.dart';
import '../domain/ask_assistant.dart';
import 'chat_bloc.dart';

class AssistantPage extends StatefulWidget {
  const AssistantPage({super.key, this.modeLabel = 'mock'});

  /// Shown in the app bar so trainees always know which backend is live.
  final String modeLabel;

  @override
  State<AssistantPage> createState() => _AssistantPageState();
}

class _AssistantPageState extends State<AssistantPage> {
  final _controller = TextEditingController();

  static const _suggestions = [
    'How do I get a birth certificate?',
    'Renew my driving licence',
    'I lost my national ID',
    'Register a business',
    'Hakuna maji, bomba limevuja',
    'What is the football score?',
  ];

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _send([String? text]) {
    final value = text ?? _controller.text;
    context.read<ChatBloc>().add(MessageSent(value));
    _controller.clear();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Smart Service Assistant'),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 8),
            child: Chip(label: Text('Mode: ${widget.modeLabel}')),
          ),
        ],
      ),
      body: SafeArea(
        child: Column(
          children: [
            const _Disclaimer(),
            Expanded(
              child: BlocBuilder<ChatBloc, ChatState>(
                builder: (context, state) => ListView(
                  // reverse: newest content sits at the bottom, always in view.
                  reverse: true,
                  padding: const EdgeInsets.all(12),
                  children: <Widget>[
                    for (final m in state.messages) _Bubble(message: m),
                    // Switch EXPRESSION over a sealed class: exhaustive, so
                    // adding a new state without handling it will not compile.
                    switch (state) {
                      ChatIdle() => const SizedBox.shrink(),
                      ChatLoading() => const _Thinking(),
                      ChatAnswered() => const SizedBox.shrink(),
                      ChatNeedsHuman(:final reason) => _NeedsHuman(reason: reason),
                      ChatError(:final error) => _ErrorBox(error: error),
                    },
                  ].reversed.toList(),
                ),
              ),
            ),
            // Always visible (not only on an empty chat), so the user can
            // jump to another common question at any time.
            BlocBuilder<ChatBloc, ChatState>(
              builder: (context, state) => _Suggestions(
                onPick: _send,
                suggestions: _suggestions,
                enabled: state is! ChatLoading,
              ),
            ),
            _InputBar(controller: _controller, onSend: _send),
          ],
        ),
      ),
    );
  }
}

class _Disclaimer extends StatelessWidget {
  const _Disclaimer();

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      width: double.infinity,
      color: scheme.secondaryContainer,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      child: Text(
        'AI answers can be wrong. Confirm with the office before paying or travelling.',
        style: TextStyle(color: scheme.onSecondaryContainer, fontSize: 12),
      ),
    );
  }
}

class _Bubble extends StatelessWidget {
  const _Bubble({required this.message});
  final ChatMessage message;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final catalogue = context.read<ServiceCatalogue>();
    final mine = message.fromUser;
    return Semantics(
      // Screen readers announce who said what, not just the raw text.
      label: mine ? 'You said' : 'Assistant said',
      child: Align(
        alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
        child: Container(
          margin: const EdgeInsets.symmetric(vertical: 4),
          padding: const EdgeInsets.all(12),
          constraints: const BoxConstraints(maxWidth: 520),
          decoration: BoxDecoration(
            color: mine ? scheme.primaryContainer : scheme.surfaceContainerHighest,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(message.text),
              if (message.serviceIds.isNotEmpty)
                Wrap(
                  spacing: 6,
                  children: [
                    for (final id in message.serviceIds)
                      ActionChip(
                        label: Text(catalogue.byId(id)?.name ?? id),
                        tooltip: 'Show service details',
                        onPressed: catalogue.byId(id) == null
                            ? null
                            : () => _showServiceDetails(context, catalogue.byId(id)!),
                      ),
                  ],
                ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Opens the catalogue entry for a suggested service. The details come from
/// the bundled catalogue (trusted data), not from the AI answer.
void _showServiceDetails(BuildContext context, ServiceItem service) {
  showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    builder: (context) {
      final text = Theme.of(context).textTheme;
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(service.name, style: text.titleLarge),
              Text(service.nameSw, style: text.titleSmall),
              const SizedBox(height: 4),
              Text(service.category, style: text.labelMedium),
              const SizedBox(height: 12),
              Text(service.description),
              if (service.documents.isNotEmpty) ...[
                const SizedBox(height: 16),
                Text('Documents to bring / Nyaraka', style: text.titleSmall),
                for (final d in service.documents) Text('• $d'),
              ],
            ],
          ),
        ),
      );
    },
  );
}

class _Suggestions extends StatelessWidget {
  const _Suggestions({
    required this.onPick,
    required this.suggestions,
    this.enabled = true,
  });
  final void Function(String) onPick;
  final List<String> suggestions;
  final bool enabled;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 48,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 12),
        itemCount: suggestions.length,
        separatorBuilder: (_, _) => const SizedBox(width: 8),
        itemBuilder: (context, i) => Center(
          child: ActionChip(
            label: Text(suggestions[i]),
            onPressed: enabled ? () => onPick(suggestions[i]) : null,
          ),
        ),
      ),
    );
  }
}

class _Thinking extends StatelessWidget {
  const _Thinking();

  @override
  Widget build(BuildContext context) => Semantics(
        label: 'Assistant is thinking',
        liveRegion: true,
        child: const Padding(
          padding: EdgeInsets.symmetric(vertical: 8),
          child: LinearProgressIndicator(),
        ),
      );
}

class _NeedsHuman extends StatelessWidget {
  const _NeedsHuman({required this.reason});
  final EscalationReason reason;

  String get _why => switch (reason) {
        EscalationReason.injection =>
          'This request cannot be handled by the assistant.',
        EscalationReason.lowConfidence =>
          'The assistant is not confident about this answer.',
        EscalationReason.modelRequested =>
          'This question needs a staff member.',
        EscalationReason.hallucination =>
          'The assistant mentioned a service we do not offer.',
        EscalationReason.none => '',
      };

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(_why),
            const SizedBox(height: 8),
            FilledButton.icon(
              // FilledButton already meets the 48x48 minimum tap target.
              onPressed: () => showTalkToHumanDialog(context),
              icon: const Icon(Icons.support_agent),
              label: const Text('Talk to a human'),
            ),
          ],
        ),
      ),
    );
  }
}

Future<void> showTalkToHumanDialog(BuildContext context) => showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Talk to a human'),
        content: const Text(
          'Call the service desk: +255 000 000 000 (placeholder)\n'
          'Or visit: District Service Centre, Mon–Fri 08:00–15:30',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('Close'),
          ),
        ],
      ),
    );

class _ErrorBox extends StatelessWidget {
  const _ErrorBox({required this.error});
  final String error;

  @override
  Widget build(BuildContext context) {
    return Card(
      color: Theme.of(context).colorScheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(error),
            const SizedBox(height: 8),
            OutlinedButton.icon(
              onPressed: () => context.read<ChatBloc>().add(const RetryRequested()),
              icon: const Icon(Icons.refresh),
              label: const Text('Retry'),
            ),
          ],
        ),
      ),
    );
  }
}

class _InputBar extends StatelessWidget {
  const _InputBar({required this.controller, required this.onSend});
  final TextEditingController controller;
  final VoidCallback onSend;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 4, 4, 8),
      child: Row(
        children: [
          Expanded(
            child: TextField(
              controller: controller,
              maxLength: 500, // Same limit as InputSanitizer.
              minLines: 1,
              maxLines: 3,
              textInputAction: TextInputAction.send,
              onSubmitted: (_) => onSend(),
              decoration: const InputDecoration(
                hintText: 'Ask about a service… / Uliza kuhusu huduma…',
                border: OutlineInputBorder(),
                counterText: '',
              ),
            ),
          ),
          IconButton(
            tooltip: 'Send',
            iconSize: 28,
            constraints: const BoxConstraints(minWidth: 56, minHeight: 56),
            onPressed: onSend,
            icon: const Icon(Icons.send),
          ),
        ],
      ),
    );
  }
}
