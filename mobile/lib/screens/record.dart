import 'dart:typed_data';

import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../record_draft.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'camera.dart';
import 'refund_account.dart';

/// Makes the record [make] of [stay] when it is not sent yet; else, or with [make] null, shows the stay's records.
void openRecord(BuildContext context, StudentStore store, MyStay stay, {String? make}) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => RecordScreen(store, stay, make: make)));

class RecordScreen extends StatefulWidget {
  const RecordScreen(this.store, this.stay, {super.key, this.make});

  final StudentStore store;
  final MyStay stay;
  final String? make;

  @override
  State<RecordScreen> createState() => _RecordScreenState();
}

class _RecordScreenState extends State<RecordScreen> {
  List<InspectionRecord>? _records;
  Catalog? _catalog;

  /// Null when there is nothing (left) to make.
  RecordDraft? _draft;
  ApiException? _error;

  /// From a send until the server's state is known again: the form must not be used.
  bool _sending = false;

  /// The stay no longer takes the record [RecordScreen.make].
  bool _tooLate = false;

  bool get _leaving => widget.make == 'CHECK_OUT';

  @override
  void initState() {
    super.initState();
    _load();
  }

  /// What the server has now decides between making and showing. A failure hides the form, unless [quiet]: sending
  /// again without knowing is not allowed (slice 17 spec 5).
  Future<void> _load({bool quiet = false}) async {
    final StudentStore(:drafts) = widget.store;
    final make = widget.make;
    try {
      final records = await widget.store.records(widget.stay.bookingId);
      RecordDraft? draft;
      Catalog? catalog;
      // Null when unknown: then the server decides.
      final stay = widget.store.stays?.where((s) => s.bookingId == widget.stay.bookingId).firstOrNull;
      final tooLate = switch (stay?.status) {
        null || 'CHECKED_IN' => false,
        'OVERSTAY' => !_leaving,
        _ => true,
      };
      final missing = make != null && records.every((r) => r.kind != make);
      if (missing && !tooLate) {
        catalog = await widget.store.catalog(widget.stay.bookingId);
        draft = (_draft ?? await drafts.read(widget.stay.bookingId, make))..keepOnly(catalog);
      } else if (make != null) {
        await drafts.clear();
      }
      if (!mounted) return;
      setState(() {
        _records = records;
        _catalog = catalog;
        _draft = draft;
        _tooLate = missing && tooLate;
        _error = null;
      });
    } on ApiException catch (e) {
      if (mounted && !quiet) setState(() => _error = e);
    }
  }

  void _change(void Function() change) {
    setState(change);
    widget.store.drafts.write(_draft!);
  }

  Future<void> _photo(List<String> into, String? itemCode) async {
    FocusScope.of(context).unfocus(); // else the keyboard comes back over the new photo
    final id = await takePhoto(context, widget.store, stay: widget.stay, kind: widget.make!, itemCode: itemCode);
    if (!mounted) return;
    if (id != null) {
      _change(() => into.add(id));
    } else {
      await _load(quiet: true); // the camera also comes back empty when the record was closed meanwhile
    }
  }

  Future<void> _send() async {
    final sure = _leaving
        ? await confirm(context, 'Nộp rồi không sửa được và không quay lại phòng được. Trả phòng?', 'Trả phòng')
        : await confirm(context, 'Nộp rồi không sửa được. Nộp biên bản?', 'Nộp');
    if (!sure || !mounted) return;
    final id = widget.stay.bookingId;
    setState(() => _sending = true);
    await (_leaving
        ? runWrite(context, () => widget.store.checkOut(id, _draft!), 'Đã trả phòng')
        : runWrite(context, () => widget.store.submitCheckIn(id, _draft!), 'Đã nộp biên bản'));
    if (mounted) await _load();
    if (mounted) setState(() => _sending = false);
  }

  @override
  Widget build(BuildContext context) {
    final records = _records;
    final error = _error;
    final making = _draft != null;
    return Scaffold(
      appBar: AppBar(title: ScreenTitle(making ? labelOf(recordKind, widget.make!) : 'Biên bản')),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 12,
          children: [
            if (_tooLate) const Notice(NoticeKind.info, 'Đơn ở này không còn nhận biên bản nữa'),
            if (_sending)
              const Center(child: CircularProgressIndicator())
            else if (error != null)
              Notice(
                NoticeKind.error,
                'Không tải được biên bản.',
                description: error.message,
                action: TextButton(onPressed: _load, child: const Text('Thử lại')),
              )
            else if (records == null)
              const Skeleton()
            else if (making)
              ..._form(_draft!, _catalog!)
            else if (records.isEmpty)
              const Notice(NoticeKind.info, 'Chưa có biên bản nào')
            else ...[
              if (_leaving)
                ListenableBuilder(
                  listenable: widget.store,
                  builder: (context, _) =>
                      widget.store.missingAccount ? MissingAccountNotice(widget.store) : const SizedBox.shrink(),
                ),
              for (final r in records) _RecordView(widget.store, r),
            ],
          ],
        ),
      ),
    );
  }

  List<Widget> _form(RecordDraft draft, Catalog catalog) {
    final missing = draft.missing(catalog);
    final categories = {for (final i in catalog.items) i.category};
    return [
      Text('Phòng ${widget.stay.room}, giường ${widget.stay.bedLabel}. Kiểm tra từng món rồi chọn tình trạng.'),
      Section(
        title: 'Ảnh toàn cảnh phòng (${draft.overview.length}/${catalog.minOverviewPhotos})',
        children: [
          Photos(widget.store, draft.overview, onRemove: (id) => _change(() => draft.overview.remove(id))),
          OutlinedButton.icon(
            onPressed: () => _photo(draft.overview, null),
            icon: const Icon(Icons.camera_alt_outlined),
            label: const Text('Chụp ảnh toàn cảnh'),
          ),
        ],
      ),
      for (final category in categories)
        _category(draft, category, [
          for (final i in catalog.items)
            if (i.category == category) i,
        ]),
      if (missing.isNotEmpty) Notice(NoticeKind.warning, 'Chưa nộp được', description: missing.join('\n')),
      ListenableBuilder(
        listenable: widget.store,
        builder: (context, _) => FilledButton(
          onPressed: missing.isNotEmpty || widget.store.busy ? null : _send,
          child: Text(_leaving ? 'Nộp biên bản và trả phòng' : 'Nộp biên bản'),
        ),
      ),
    ];
  }

  Widget _category(RecordDraft draft, String category, List<CatalogItem> items) => Section(
    title: category,
    trailing: TextButton(
      onPressed: () => _change(() {
        for (final i in items) {
          draft.item(i.code).condition ??= 'OK';
        }
      }),
      child: const Text('Tất cả Tốt'),
    ),
    children: [for (final i in items) _item(draft.item(i.code), i)],
  );

  Widget _item(ItemDraft draft, CatalogItem item) {
    // A stay rolled over from the term before has no check-in record of its own.
    final atCheckIn = !_leaving
        ? null
        : _records!
              .where((r) => r.kind == 'CHECK_IN')
              .expand((r) => r.items)
              .where((i) => i.code == item.code)
              .firstOrNull;
    return Column(
      key: ValueKey('item-${item.code}'),
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        const Divider(height: 8),
        Wrap(
          spacing: 8,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text(item.name, style: const TextStyle(fontWeight: FontWeight.bold)),
            Text(labelOf(itemScope, item.scope), style: Theme.of(context).textTheme.bodySmall),
          ],
        ),
        if (item.condition != 'OK') Text('Sổ tài sản đang ghi: ${labelOf(condition, item.condition)}'),
        if (atCheckIn != null)
          Text(
            'Lúc nhận: ${labelOf(condition, atCheckIn.condition)}${atCheckIn.note == null ? '' : ' (${atCheckIn.note})'}',
          ),
        SegmentedButton<String>(
          segments: [
            for (final MapEntry(key: code, value: label) in condition.entries)
              ButtonSegment(value: code, label: Text(label)),
          ],
          selected: {?draft.condition},
          emptySelectionAllowed: true,
          showSelectedIcon: false,
          onSelectionChanged: (s) {
            if (s.isNotEmpty) _change(() => draft.condition = s.single);
          },
        ),
        if (draft.broken) ...[
          TextFormField(
            initialValue: draft.note,
            maxLength: 500,
            minLines: 1,
            maxLines: 4,
            decoration: const InputDecoration(labelText: 'Hỏng, mất thế nào?', counterText: ''),
            onChanged: (text) => _change(() => draft.note = text),
          ),
          Photos(widget.store, draft.photoIds, onRemove: (id) => _change(() => draft.photoIds.remove(id))),
          OutlinedButton.icon(
            onPressed: () => _photo(draft.photoIds, item.code),
            icon: const Icon(Icons.camera_alt_outlined),
            label: const Text('Chụp ảnh'),
          ),
        ],
      ],
    );
  }
}

/// A record that was sent, or closed by the system.
class _RecordView extends StatelessWidget {
  const _RecordView(this.store, this.record);

  final StudentStore store;
  final InspectionRecord record;

  @override
  Widget build(BuildContext context) {
    final good = [
      for (final i in record.items)
        if (i.condition == 'OK') i.name,
    ];
    return Section(
      title: labelOf(recordKind, record.kind),
      trailing: record.autoAccepted ? const StatusTag('Tự chốt', 'RESERVED') : null,
      children: [
        Text('${record.autoAccepted ? 'Chốt' : 'Nộp'} lúc ${formatVn(record.createdAt)}'),
        if (record.note != null) Text(record.note!),
        for (final i in record.items)
          if (i.condition != 'OK') ...[
            Text('${i.name}: ${labelOf(condition, i.condition)}', style: const TextStyle(fontWeight: FontWeight.bold)),
            if (i.note != null) Text(i.note!),
            Photos(store, record.itemPhotos[i.code] ?? const []),
          ],
        if (good.isNotEmpty) Text('${good.length} mục tốt: ${good.join(', ')}'),
        if (record.overviewPhotoIds.isNotEmpty) ...[
          const Text('Ảnh phòng', style: TextStyle(fontWeight: FontWeight.bold)),
          Photos(store, record.overviewPhotoIds),
        ],
      ],
    );
  }
}

/// Small pictures of stored photos.
class Photos extends StatelessWidget {
  const Photos(this.store, this.ids, {super.key, this.onRemove});

  final StudentStore store;
  final List<String> ids;
  final void Function(String id)? onRemove;

  @override
  Widget build(BuildContext context) => Wrap(
    spacing: 8,
    runSpacing: 8,
    children: [
      for (final id in ids)
        Column(
          key: ValueKey(id),
          mainAxisSize: MainAxisSize.min,
          children: [
            _Thumbnail(store, id),
            if (onRemove != null)
              IconButton(tooltip: 'Bỏ ảnh', icon: const Icon(Icons.delete_outline), onPressed: () => onRemove!(id)),
          ],
        ),
    ],
  );
}

/// A photo read through the API with the login; tap to see it whole.
class _Thumbnail extends StatefulWidget {
  const _Thumbnail(this.store, this.id);

  final StudentStore store;
  final String id;

  @override
  State<_Thumbnail> createState() => _ThumbnailState();
}

class _ThumbnailState extends State<_Thumbnail> {
  late Future<Uint8List> _bytes = widget.store.photo(widget.id);

  @override
  Widget build(BuildContext context) => SizedBox(
    width: 96,
    height: 128,
    child: FutureBuilder(
      future: _bytes,
      builder: (context, photo) => switch (photo) {
        AsyncSnapshot(hasError: true) => IconButton(
          tooltip: 'Tải lại ảnh',
          icon: const Icon(Icons.refresh),
          onPressed: () => setState(() {
            _bytes = widget.store.photo(widget.id);
          }),
        ),
        AsyncSnapshot(hasData: true, connectionState: ConnectionState.done) => InkWell(
          onTap: () => showDialog<void>(
            context: context,
            builder: (_) => Dialog(child: InteractiveViewer(maxScale: 6, child: Image.memory(photo.data!))),
          ),
          child: Image.memory(photo.data!, fit: BoxFit.cover, cacheWidth: 288, semanticLabel: 'Ảnh biên bản'),
        ),
        _ => const SkeletonBox(),
      },
    ),
  );
}
