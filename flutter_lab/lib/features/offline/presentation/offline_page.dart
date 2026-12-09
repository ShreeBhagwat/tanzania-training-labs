import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:material_ui/material_ui.dart';

import '../../../core/catalogue/service_catalogue.dart';
import '../../../core/catalogue/service_item.dart';
import '../domain/outbox_item.dart';
import 'outbox_cubit.dart';

class OfflinePage extends StatefulWidget {
  const OfflinePage({super.key});

  @override
  State<OfflinePage> createState() => _OfflinePageState();
}

class _OfflinePageState extends State<OfflinePage> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final catalogue = context.read<ServiceCatalogue>();
    final results = catalogue.search(_query);
    return Scaffold(
      appBar: AppBar(title: const Text('Services (offline-first)')),
      body: BlocBuilder<OutboxCubit, OutboxState>(
        builder: (context, state) {
          final cubit = context.read<OutboxCubit>();
          return ListView(
            children: [
              SyncBanner(state: state),
              if (cubit.canSimulateOffline)
                SwitchListTile(
                  title: const Text('Simulate offline'),
                  subtitle: const Text('Trainer demo: pretend the network is down'),
                  value: state.simulatingOffline,
                  onChanged: cubit.setSimulatedOffline,
                ),
              Padding(
                padding: const EdgeInsets.all(12),
                child: TextField(
                  decoration: const InputDecoration(
                    prefixIcon: Icon(Icons.search),
                    labelText: 'Search services / Tafuta huduma',
                    border: OutlineInputBorder(),
                  ),
                  onChanged: (v) => setState(() => _query = v),
                ),
              ),
              if (results.isEmpty)
                const ListTile(title: Text('No matching service')),
              for (final s in results)
                ListTile(
                  title: Text(s.name),
                  subtitle: Text('${s.nameSw} · ${s.category}'),
                  trailing: const Icon(Icons.chevron_right),
                  onTap: () => _openRequestForm(context, s),
                ),
              const Divider(),
              ListTile(
                title: Text('Outbox (${state.items.length})',
                    style: Theme.of(context).textTheme.titleMedium),
                trailing: TextButton(
                  onPressed: state.items.any((i) => i.status == OutboxStatus.sent)
                      ? cubit.clearSent
                      : null,
                  child: const Text('Clear sent'),
                ),
              ),
              for (final item in state.items.reversed) _OutboxTile(item: item),
              const SizedBox(height: 24),
            ],
          );
        },
      ),
    );
  }

  Future<void> _openRequestForm(BuildContext context, ServiceItem service) async {
    final cubit = context.read<OutboxCubit>();
    final payload = await showDialog<Map<String, dynamic>>(
      context: context,
      builder: (_) => _RequestDialog(service: service),
    );
    if (payload != null) await cubit.submit(payload);
  }
}

/// Honest status banner: offline / sending / waiting / all sent.
class SyncBanner extends StatelessWidget {
  const SyncBanner({super.key, required this.state});
  final OutboxState state;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (color, icon) = switch (state) {
      OutboxState(online: false) => (scheme.errorContainer, Icons.cloud_off),
      OutboxState(syncing: true) => (scheme.tertiaryContainer, Icons.sync),
      OutboxState(pendingCount: > 0) => (scheme.tertiaryContainer, Icons.schedule),
      _ => (scheme.primaryContainer, Icons.cloud_done),
    };
    return Semantics(
      liveRegion: true,
      child: Container(
        color: color,
        padding: const EdgeInsets.all(12),
        child: Row(
          children: [
            Icon(icon),
            const SizedBox(width: 12),
            Expanded(child: Text(state.bannerText)),
          ],
        ),
      ),
    );
  }
}

class _OutboxTile extends StatelessWidget {
  const _OutboxTile({required this.item});
  final OutboxItem item;

  @override
  Widget build(BuildContext context) {
    final (label, icon) = switch (item.status) {
      OutboxStatus.pending => ('Waiting (attempts: ${item.attempts})', Icons.schedule),
      OutboxStatus.sent => ('Sent', Icons.check_circle),
      OutboxStatus.failed => ('Failed — contact office', Icons.error),
    };
    return ListTile(
      leading: Icon(icon),
      title: Text('${item.payload['serviceName'] ?? item.payload['serviceId']}'),
      subtitle: Text('$label\nKey: ${item.idempotencyKey.substring(0, 8)}…'),
      isThreeLine: true,
    );
  }
}

class _RequestDialog extends StatefulWidget {
  const _RequestDialog({required this.service});
  final ServiceItem service;

  @override
  State<_RequestDialog> createState() => _RequestDialogState();
}

class _RequestDialogState extends State<_RequestDialog> {
  final _form = GlobalKey<FormState>();
  final _name = TextEditingController();
  final _location = TextEditingController();
  final _notes = TextEditingController();

  @override
  void dispose() {
    _name.dispose();
    _location.dispose();
    _notes.dispose();
    super.dispose();
  }

  String? _required(String? v) =>
      (v == null || v.trim().isEmpty) ? 'Required' : null;

  @override
  Widget build(BuildContext context) {
    final s = widget.service;
    return AlertDialog(
      title: Text('Request: ${s.name}'),
      content: Form(
        key: _form,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(s.description),
              if (s.documents.isNotEmpty)
                Text('Documents: ${s.documents.join(', ')}'),
              TextFormField(
                controller: _name,
                decoration: const InputDecoration(labelText: 'Full name'),
                validator: _required,
              ),
              TextFormField(
                controller: _location,
                decoration: const InputDecoration(labelText: 'Ward / village'),
                validator: _required,
              ),
              TextFormField(
                controller: _notes,
                decoration: const InputDecoration(labelText: 'Notes (optional)'),
                maxLines: 2,
              ),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Cancel'),
        ),
        FilledButton(
          onPressed: () {
            if (!_form.currentState!.validate()) return;
            Navigator.of(context).pop(<String, dynamic>{
              'serviceId': s.id,
              'serviceName': s.name,
              'fullName': _name.text.trim(),
              'location': _location.text.trim(),
              'notes': _notes.text.trim(),
            });
          },
          child: const Text('Save & send'),
        ),
      ],
    );
  }
}
