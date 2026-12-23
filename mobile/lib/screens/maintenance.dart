import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'camera.dart';
import 'record.dart';

const _maxPhotos = 5;

void openMaintenance(BuildContext context, StudentStore store, MyStay stay) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => MaintenanceScreen(store, stay)));

/// The tickets of the room [stay] lives in, and the way to report a new one (spec 2026-12-22 §5).
class MaintenanceScreen extends StatefulWidget {
  const MaintenanceScreen(this.store, this.stay, {super.key});

  final StudentStore store;
  final MyStay stay;

  @override
  State<MaintenanceScreen> createState() => _MaintenanceScreenState();
}

class _MaintenanceScreenState extends Loading<MaintenanceScreen, List<MaintenanceRequest>> {
  @override
  String get loadError => 'Không tải được phiếu sửa chữa.';

  @override
  Future<List<MaintenanceRequest>> load() => widget.store.maintenance();

  Future<void> _open(Widget screen) async {
    await Navigator.push(context, MaterialPageRoute<void>(builder: (_) => screen));
    await reload();
  }

  @override
  Widget build(BuildContext context) {
    final list = data;
    return Scaffold(
      appBar: AppBar(title: const ScreenTitle('Sửa chữa')),
      body: RefreshIndicator(
        onRefresh: reload,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            ...errorNotice,
            FilledButton(
              onPressed: list == null
                  ? null
                  : () => _open(
                      _ReportScreen(
                        widget.store,
                        widget.stay,
                        open: [
                          for (final r in list)
                            if (const ['OPEN', 'IN_PROGRESS', 'RESOLVED'].contains(r.status)) r,
                        ],
                      ),
                    ),
              child: const Text('Báo hư hỏng'),
            ),
            const SizedBox(height: 8),
            if (list != null && list.isEmpty) const Text('Phòng chưa có phiếu sửa chữa nào.'),
            for (final r in list ?? <MaintenanceRequest>[])
              Card(
                child: ListTile(
                  title: Text('${r.code} · ${labelOf(maintenanceCategory, r.category)}'),
                  subtitle: Text('${formatVn(r.createdAt)} · ${r.reporterName}'),
                  trailing: StatusTag(labelOf(maintenanceStatus, r.status), r.status),
                  onTap: () => _open(_DetailScreen(widget.store, r.id)),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _ReportScreen extends StatefulWidget {
  const _ReportScreen(this.store, this.stay, {required this.open});

  final StudentStore store;
  final MyStay stay;

  /// Tickets of the room not closed yet: the same damage may already be reported.
  final List<MaintenanceRequest> open;

  @override
  State<_ReportScreen> createState() => _ReportScreenState();
}

class _ReportScreenState extends State<_ReportScreen> {
  String? _category;
  String _urgency = 'NORMAL';
  final _description = TextEditingController();
  bool _staffMayEnter = false;
  final _photos = <String>[];
  bool _tried = false;
  List<MyAsset> _assets = const [];
  int? _asset;

  @override
  void initState() {
    super.initState();
    _loadAssets();
  }

  /// Naming the thing is optional: without the list the report still goes out.
  Future<void> _loadAssets() async {
    try {
      final assets = await widget.store.assets();
      if (mounted) setState(() => _assets = assets);
    } on ApiException catch (_) {}
  }

  @override
  void dispose() {
    _description.dispose();
    super.dispose();
  }

  Future<void> _shoot() async {
    final id = await takePhoto(context, widget.store, stay: widget.stay, kind: 'MAINTENANCE');
    if (id != null && mounted) setState(() => _photos.add(id));
  }

  Future<void> _send() async {
    setState(() => _tried = true);
    final description = _description.text.trim();
    if (_category == null || description.isEmpty) return;
    final body = <String, Object>{
      'category': _category!,
      'description': description,
      'urgency': _urgency,
      'staffMayEnter': _staffMayEnter,
      'photoIds': _photos,
      'assetId': ?_asset,
    };
    if (await runWrite(context, () => widget.store.reportProblem(body), 'Đã gửi phiếu sửa chữa') && mounted) {
      Navigator.pop(context);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Báo hư hỏng')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) => SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            if (widget.open.isNotEmpty)
              Notice(
                NoticeKind.info,
                'Phòng đang có phiếu chưa đóng',
                description: [
                  for (final r in widget.open)
                    '${r.code} · ${labelOf(maintenanceCategory, r.category)} · ${labelOf(maintenanceStatus, r.status)}',
                ].join('\n'),
              ),
            Section(
              title: 'Loại hư hỏng',
              children: [
                Wrap(
                  spacing: 8,
                  children: [
                    for (final MapEntry(:key, :value) in maintenanceCategory.entries)
                      ChoiceChip(
                        label: Text(value),
                        selected: _category == key,
                        onSelected: (_) => setState(() => _category = key),
                      ),
                  ],
                ),
                if (_tried && _category == null)
                  Text('Chọn loại hư hỏng.', style: TextStyle(color: Theme.of(context).colorScheme.error)),
                if (_assets.isNotEmpty)
                  DropdownButtonFormField<int?>(
                    key: const ValueKey('asset'),
                    isExpanded: true,
                    initialValue: _asset,
                    decoration: const InputDecoration(labelText: 'Món bị hỏng (không bắt buộc)'),
                    items: [
                      const DropdownMenuItem(child: Text('Không chọn')),
                      for (final a in _assets)
                        DropdownMenuItem(
                          value: a.id,
                          child: Text(
                            a.scope == 'SHARED' ? '${a.name} (đồ chung)' : a.name,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                    ],
                    onChanged: (v) => setState(() {
                      _asset = v;
                      _category = _assets.where((a) => a.id == v).firstOrNull?.requestCategory ?? _category;
                    }),
                  ),
                Wrap(
                  spacing: 8,
                  children: [
                    for (final MapEntry(:key, :value) in maintenanceUrgency.entries)
                      ChoiceChip(
                        label: Text(value),
                        selected: _urgency == key,
                        onSelected: (_) => setState(() => _urgency = key),
                      ),
                  ],
                ),
                TextField(
                  key: const ValueKey('description'),
                  controller: _description,
                  maxLength: 2000,
                  maxLines: 4,
                  decoration: InputDecoration(
                    labelText: 'Mô tả hư hỏng',
                    hintText: 'Ở đâu, từ khi nào, có nguy hiểm không',
                    errorText: _tried && _description.text.trim().isEmpty ? 'Nhập mô tả hư hỏng.' : null,
                  ),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Cho phép cán bộ vào phòng sửa khi mình vắng mặt'),
                  value: _staffMayEnter,
                  onChanged: (v) => setState(() => _staffMayEnter = v),
                ),
              ],
            ),
            Section(
              title: 'Ảnh',
              trailing: Text('${_photos.length}/$_maxPhotos ảnh'),
              children: [
                Photos(widget.store, _photos, onRemove: (id) => setState(() => _photos.remove(id))),
                OutlinedButton(
                  onPressed: _photos.length >= _maxPhotos || widget.store.busy ? null : _shoot,
                  child: const Text('Chụp ảnh'),
                ),
              ],
            ),
            FilledButton(onPressed: widget.store.busy ? null : _send, child: const Text('Gửi phiếu')),
          ],
        ),
      ),
    ),
  );
}

class _DetailScreen extends StatefulWidget {
  const _DetailScreen(this.store, this.id);

  final StudentStore store;
  final int id;

  @override
  State<_DetailScreen> createState() => _DetailScreenState();
}

class _DetailScreenState extends Loading<_DetailScreen, MaintenanceDetail> {
  bool _reopening = false;
  bool _tried = false;
  final _reason = TextEditingController();

  @override
  String get loadError => 'Không tải được phiếu sửa chữa.';

  @override
  Future<MaintenanceDetail> load() => widget.store.maintenanceDetail(widget.id);

  @override
  void dispose() {
    _reason.dispose();
    super.dispose();
  }

  Future<void> _do(Future<bool> Function() write, String done) async {
    final ok = await runWrite(context, write, done);
    if (!mounted) return;
    if (ok) setState(() => _reopening = false);
    // Refused too: the ticket changed meanwhile (closed by the job, say), so the buttons must follow it.
    await reload();
  }

  Future<void> _sendReason() async {
    setState(() => _tried = true);
    final reason = _reason.text.trim();
    if (reason.isNotEmpty) await _do(() => widget.store.reopenRequest(widget.id, reason), 'Đã báo cán bộ sửa lại');
  }

  @override
  Widget build(BuildContext context) {
    final d = data;
    final store = widget.store;
    return Scaffold(
      appBar: AppBar(title: ScreenTitle(d?.request.code ?? 'Phiếu sửa chữa')),
      body: ListenableBuilder(
        listenable: store,
        builder: (context, _) => SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 8,
            children: [
              ...errorNotice,
              if (d != null) ...[
                Section(
                  children: [
                    Align(
                      alignment: Alignment.centerLeft,
                      child: StatusTag(labelOf(maintenanceStatus, d.request.status), d.request.status),
                    ),
                    InfoRow('Loại', labelOf(maintenanceCategory, d.request.category)),
                    InfoRow('Mức', labelOf(maintenanceUrgency, d.request.urgency)),
                    InfoRow('Phòng', d.request.roomLabel),
                    if (d.request.asset != null) InfoRow('Món bị hỏng', d.request.asset!),
                    Text(d.request.description),
                    if (d.photoIds.isNotEmpty) Photos(store, d.photoIds),
                    if (d.request.status == 'RESOLVED' && d.request.confirmBy != null)
                      Text('Hãy xác nhận trước ${formatVn(d.request.confirmBy!)}; quá hạn phiếu tự đóng.'),
                    if (d.actions.contains('CONFIRM'))
                      FilledButton(
                        onPressed: store.busy
                            ? null
                            : () => _do(() => store.confirmFixed(widget.id), 'Cảm ơn bạn đã xác nhận'),
                        child: const Text('Đã sửa xong'),
                      ),
                    if (d.actions.contains('REOPEN') && !_reopening)
                      OutlinedButton(
                        onPressed: () => setState(() {
                          _reopening = true;
                          _tried = false;
                        }),
                        child: const Text('Chưa sửa xong'),
                      ),
                    if (_reopening) ...[
                      TextField(
                        key: const ValueKey('reason'),
                        controller: _reason,
                        maxLength: 2000,
                        maxLines: 3,
                        decoration: InputDecoration(
                          labelText: 'Điều gì chưa ổn?',
                          errorText: _tried && _reason.text.trim().isEmpty ? 'Nhập điều chưa ổn.' : null,
                        ),
                      ),
                      FilledButton(onPressed: store.busy ? null : _sendReason, child: const Text('Gửi')),
                    ],
                    if (d.actions.contains('CANCEL'))
                      OutlinedButton(
                        onPressed: store.busy
                            ? null
                            : () async {
                                if (await confirm(context, 'Hủy phiếu ${d.request.code}?', 'Hủy phiếu') && mounted) {
                                  await _do(() => store.cancelRequest(widget.id), 'Đã hủy phiếu');
                                }
                              },
                        child: const Text('Hủy phiếu'),
                      ),
                  ],
                ),
                Section(
                  title: 'Lịch sử',
                  children: [
                    for (final e in d.events)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(labelOf(maintenanceEvent, e.kind)),
                        subtitle: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [Text('${e.actorLabel} · ${formatVn(e.at)}'), if (e.note != null) Text(e.note!)],
                        ),
                      ),
                  ],
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
