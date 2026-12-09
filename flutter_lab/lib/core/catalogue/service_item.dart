import 'package:equatable/equatable.dart';

/// One public service in the local catalogue (shared by Assistant + Offline).
class ServiceItem extends Equatable {
  const ServiceItem({
    required this.id,
    required this.name,
    required this.nameSw,
    required this.category,
    required this.description,
    required this.keywords,
    required this.documents,
  });

  factory ServiceItem.fromJson(Map<String, dynamic> json) => ServiceItem(
        id: json['id'] as String,
        name: json['name'] as String,
        nameSw: json['nameSw'] as String,
        category: json['category'] as String? ?? 'General',
        description: json['description'] as String? ?? '',
        keywords: List<String>.from(json['keywords'] as List? ?? const []),
        documents: List<String>.from(json['documents'] as List? ?? const []),
      );

  final String id;
  final String name;

  /// Swahili name, shown under the English one.
  final String nameSw;
  final String category;
  final String description;
  final List<String> keywords;
  final List<String> documents;

  @override
  List<Object?> get props => [id];
}
