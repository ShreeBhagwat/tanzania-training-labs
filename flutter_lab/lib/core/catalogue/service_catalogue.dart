import 'dart:convert';

import 'service_item.dart';

/// The bundled, offline service catalogue. It is the "source of truth" the
/// AI answers are checked against (see AnswerGuard).
class ServiceCatalogue {
  ServiceCatalogue(List<ServiceItem> items)
      : items = List.unmodifiable(items),
        _byId = {for (final s in items) s.id: s};

  /// Parses the JSON text of `assets/catalogue.json`.
  ///
  // TODO(trainee): For a large catalogue (thousands of services) this parse
  // can drop frames on a cheap phone. Move it off the UI thread with
  // `compute(ServiceCatalogue.parse, text)` or `Isolate.run(() => parse(text))`
  // in CatalogueLoader and measure the difference in DevTools.
  static ServiceCatalogue parse(String jsonText) {
    final root = jsonDecode(jsonText) as Map<String, dynamic>;
    final list = (root['services'] as List).cast<Map<String, dynamic>>();
    return ServiceCatalogue(list.map(ServiceItem.fromJson).toList());
  }

  final List<ServiceItem> items;
  final Map<String, ServiceItem> _byId;

  Set<String> get ids => _byId.keys.toSet();

  ServiceItem? byId(String id) => _byId[id];

  /// Case-insensitive local search over name, Swahili name and keywords.
  /// Works with no network at all.
  List<ServiceItem> search(String query) {
    final q = query.trim().toLowerCase();
    if (q.isEmpty) return items;
    return items.where((s) {
      return s.name.toLowerCase().contains(q) ||
          s.nameSw.toLowerCase().contains(q) ||
          s.keywords.any((k) => k.toLowerCase().contains(q));
    }).toList();
  }
}
