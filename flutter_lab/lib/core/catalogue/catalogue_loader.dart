import 'package:flutter/services.dart';

import 'service_catalogue.dart';

/// Loads the catalogue bundled with the app (works offline, first launch).
class CatalogueLoader {
  static const assetPath = 'assets/catalogue.json';

  static Future<ServiceCatalogue> loadFromAssets([AssetBundle? bundle]) async {
    final text = await (bundle ?? rootBundle).loadString(assetPath);
    return ServiceCatalogue.parse(text);
  }
}
