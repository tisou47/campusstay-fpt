import 'dart:convert';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'models.dart';

/// One item of a record being made. [note] and [photoIds] only count while the item is not OK.
class ItemDraft {
  ItemDraft();

  ItemDraft.fromJson(Json j)
    : condition = j['condition'],
      note = j['note'],
      photoIds = (j['photoIds'] as List).cast<String>().toList();

  String? condition;
  String note = '';
  List<String> photoIds = [];

  bool get broken => condition != null && condition != 'OK';
}

/// An inspection record not sent yet: the conditions chosen and the ids of photos already uploaded.
class RecordDraft {
  RecordDraft(this.bookingId, this.kind);

  final int bookingId;

  /// CHECK_IN or CHECK_OUT.
  final String kind;
  final items = <String, ItemDraft>{};
  final overview = <String>[];

  ItemDraft item(String code) => items.putIfAbsent(code, ItemDraft.new);

  /// Drops items the catalog no longer has: the server would refuse the whole record.
  void keepOnly(Catalog catalog) {
    final codes = {for (final i in catalog.items) i.code};
    items.removeWhere((code, _) => !codes.contains(code));
  }

  /// What still stops it from being sent, ready to show; the same rules as the server's.
  List<String> missing(Catalog catalog) {
    final unset = [
      for (final i in catalog.items)
        if (item(i.code).condition == null) i.name,
    ];
    final photos = overview.length + items.values.where((i) => i.broken).fold(0, (n, i) => n + i.photoIds.length);
    return [
      if (unset.isNotEmpty) 'Còn ${unset.length} mục chưa chọn tình trạng: ${unset.join(', ')}',
      for (final i in catalog.items)
        if (item(i.code).broken) ...[
          if (item(i.code).note.trim().isEmpty) '${i.name}: cần ghi chú',
          if (item(i.code).photoIds.isEmpty) '${i.name}: cần ảnh',
        ],
      if (overview.length < catalog.minOverviewPhotos)
        'Cần thêm ${catalog.minOverviewPhotos - overview.length} ảnh toàn cảnh',
      if (photos > catalog.maxPhotos)
        'Có $photos ảnh, tối đa ${catalog.maxPhotos}: hãy bỏ bớt ${photos - catalog.maxPhotos} ảnh',
    ];
  }

  /// The body the backend wants.
  Json toJson() => {
    'items': [
      for (final MapEntry(key: code, value: i) in items.entries)
        {
          'code': code,
          'condition': i.condition,
          if (i.broken) ...{'note': i.note.trim(), 'photoIds': i.photoIds},
        },
    ],
    'overviewPhotoIds': overview,
  };
}

/// Keeps one unfinished record on the phone, for when Android closes the app behind the camera. The photos themselves
/// are on the server. Losing it only means ticking again, so no failure here is reported.
class DraftBox {
  DraftBox(this._storage);

  static const _key = 'record_draft';

  final FlutterSecureStorage _storage;

  /// What was kept for this very record, else an empty one.
  Future<RecordDraft> read(int bookingId, String kind) async {
    try {
      final text = await _storage.read(key: _key);
      if (text != null) {
        final json = jsonDecode(text) as Json;
        if (json['bookingId'] == bookingId && json['kind'] == kind) {
          return RecordDraft(bookingId, kind)
            ..items.addAll({
              for (final MapEntry(:key, :value) in (json['items'] as Json).entries) key: ItemDraft.fromJson(value),
            })
            ..overview.addAll((json['overview'] as List).cast<String>());
        }
      }
    } catch (_) {
      // Unreadable: start again.
    }
    return RecordDraft(bookingId, kind);
  }

  /// Replaces whatever was kept before.
  Future<void> write(RecordDraft draft) async {
    try {
      await _storage.write(
        key: _key,
        value: jsonEncode({
          'bookingId': draft.bookingId,
          'kind': draft.kind,
          'items': {
            for (final MapEntry(key: code, value: i) in draft.items.entries)
              code: {'condition': i.condition, 'note': i.note, 'photoIds': i.photoIds},
          },
          'overview': draft.overview,
        }),
      );
    } catch (_) {
      // Still on screen.
    }
  }

  Future<void> clear() async {
    try {
      await _storage.delete(key: _key);
    } catch (_) {
      // Bound to one booking: nobody else can open it.
    }
  }
}
