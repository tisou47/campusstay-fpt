import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// [living]: checked in now, so a request may be sent; otherwise only the old requests show.
void openRoomChange(BuildContext context, StudentStore store, {required bool living}) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => RoomChangeScreen(store, living: living)));

String _diffText(num diff) => diff > 0
    ? 'Thu thêm ${formatVnd(diff)}'
    : diff < 0
    ? 'Hoàn ${formatVnd(-diff)}'
    : 'Không chênh lệch';

/// The student's room-change requests and the invitations to swap beds (spec 2026-12-22 doi-phong §5.4).
class RoomChangeScreen extends StatefulWidget {
  const RoomChangeScreen(this.store, {super.key, required this.living});

  final StudentStore store;
  final bool living;

  @override
  State<RoomChangeScreen> createState() => _RoomChangeScreenState();
}

class _RoomChangeScreenState extends Loading<RoomChangeScreen, (List<RoomChange>, RoomChangeOptions)> {
  @override
  String get loadError => 'Không tải được đơn đổi phòng.';

  @override
  Future<(List<RoomChange>, RoomChangeOptions)> load() async =>
      (await widget.store.roomChanges(), await widget.store.roomChangeOptions());

  Future<void> _send(RoomChangeOptions options) async {
    await Navigator.push(context, MaterialPageRoute<void>(builder: (_) => _SendScreen(widget.store, options)));
    await reload();
  }

  Future<void> _ask(String question, String action, Future<bool> Function() write, String done) async {
    if (!await confirm(context, question, action) || !mounted) return;
    await runWrite(context, write, done);
    // Refused too: the request changed meanwhile, so the buttons must follow it.
    if (mounted) await reload();
  }

  @override
  Widget build(BuildContext context) {
    final options = data?.$2;
    return Scaffold(
      appBar: AppBar(title: const ScreenTitle('Đổi phòng')),
      body: ListenableBuilder(
        listenable: widget.store,
        builder: (context, _) => RefreshIndicator(
          onRefresh: reload,
          child: SingleChildScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 8,
              children: [
                ...errorNotice,
                if (widget.living) ...[
                  FilledButton(
                    onPressed: options != null && options.canSend ? () => _send(options) : null,
                    child: const Text('Xin đổi phòng'),
                  ),
                  if (options?.blockedReason != null) Text(options!.blockedReason!),
                ],
                if (data != null && data!.$1.isEmpty) const Text('Bạn chưa có đơn đổi phòng nào.'),
                for (final r in data?.$1 ?? <RoomChange>[]) _card(r),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _card(RoomChange r) {
    final store = widget.store;
    return Section(
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            Text('${r.code} · ${labelOf(roomChangeKind, r.kind)}', style: const TextStyle(fontWeight: FontWeight.bold)),
            StatusTag(labelOf(roomChangeStatus, r.status), r.status),
          ],
        ),
        Text(
          r.kind == 'MOVE'
              ? 'Từ ${r.bedLabel}${r.wantedRoomTypeName == null ? '' : ', mong muốn ${r.wantedRoomTypeName}'}'
              : r.incoming
              ? '${r.studentName} (${r.studentCode}, ${r.bedLabel}) muốn hoán đổi giường với bạn'
              : 'Hoán đổi với ${r.partnerCode}${r.partnerName == null ? '' : ' — ${r.partnerName}, ${r.partnerBedLabel}'}',
        ),
        Text('Lý do: ${r.reason}'),
        if (r.decisionNote != null) Text('Ghi chú: ${r.decisionNote}'),
        Text('Gửi lúc ${formatVn(r.createdAt)}'),
        if (r.status == 'INVITED' && r.respondBy != null) Text('Trả lời trước ${formatVn(r.respondBy!)}'),
        if (r.actions.contains('ACCEPT'))
          FilledButton(
            onPressed: store.busy
                ? null
                : () => _ask(
                    'Khi quản lý duyệt, bạn chuyển sang giường ${r.bedLabel} và ${r.studentName} chuyển sang giường '
                        '${r.partnerBedLabel} của bạn.',
                    'Đồng ý hoán đổi',
                    () => store.acceptRoomChange(r.id),
                    'Đã đồng ý, chờ quản lý duyệt',
                  ),
            child: const Text('Đồng ý'),
          ),
        if (r.actions.contains('DECLINE'))
          OutlinedButton(
            onPressed: store.busy
                ? null
                : () => _ask(
                    'Từ chối lời mời của ${r.studentName}?',
                    'Từ chối lời mời',
                    () => store.declineRoomChange(r.id),
                    'Đã từ chối lời mời',
                  ),
            child: const Text('Từ chối'),
          ),
        if (r.actions.contains('CANCEL'))
          OutlinedButton(
            onPressed: store.busy
                ? null
                : () => _ask(
                    'Hủy đơn ${r.code}? Đơn đã hủy không mở lại được.',
                    'Đồng ý hủy',
                    () => store.cancelRoomChange(r.id),
                    'Đã hủy đơn',
                  ),
            child: const Text('Hủy đơn'),
          ),
      ],
    );
  }
}

class _SendScreen extends StatefulWidget {
  const _SendScreen(this.store, this.options);

  final StudentStore store;
  final RoomChangeOptions options;

  @override
  State<_SendScreen> createState() => _SendScreenState();
}

class _SendScreenState extends State<_SendScreen> {
  static const _noType = 0;

  String _kind = 'MOVE';
  int _wanted = _noType;
  final _partner = TextEditingController();
  final _reason = TextEditingController();
  bool _tried = false;

  @override
  void dispose() {
    _partner.dispose();
    _reason.dispose();
    super.dispose();
  }

  Future<void> _send() async {
    setState(() => _tried = true);
    final partner = _partner.text.trim();
    final reason = _reason.text.trim();
    final swap = _kind == 'SWAP';
    if (reason.isEmpty || swap && partner.isEmpty) return;
    final body = <String, Object>{
      'kind': _kind,
      'reason': reason,
      if (swap) 'partnerStudentCode': partner,
      if (!swap && _wanted != _noType) 'wantedRoomTypeId': _wanted,
    };
    final done = swap ? 'Đã gửi lời mời hoán đổi' : 'Đã gửi đơn đổi phòng';
    if (await runWrite(context, () => widget.store.sendRoomChange(body), done) && mounted) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Gửi đơn đổi phòng')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) => SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            Wrap(
              spacing: 8,
              children: [
                for (final MapEntry(:key, :value) in roomChangeKind.entries)
                  ChoiceChip(
                    label: Text(value),
                    selected: _kind == key,
                    onSelected: (_) => setState(() => _kind = key),
                  ),
              ],
            ),
            if (_kind == 'MOVE')
              Section(
                title: 'Loại phòng mong muốn',
                children: [
                  RadioGroup<int>(
                    groupValue: _wanted,
                    onChanged: (v) => setState(() => _wanted = v!),
                    child: Column(
                      children: [
                        const RadioListTile(
                          value: _noType,
                          contentPadding: EdgeInsets.zero,
                          title: Text('Không yêu cầu'),
                          subtitle: Text('Quản lý chỉ xếp phòng không đắt hơn phòng hiện tại'),
                        ),
                        for (final t in widget.options.roomTypes)
                          RadioListTile(
                            value: t.roomTypeId,
                            contentPadding: EdgeInsets.zero,
                            title: Text(t.name),
                            subtitle: Text(t.price == null ? 'Chưa có giá kỳ này' : _diffText(t.diff)),
                          ),
                      ],
                    ),
                  ),
                  const Text(
                    'Tiền chênh ước tính đến hôm nay. Nếu phải trả thêm, bạn nhận hóa đơn hạn 7 ngày khi đơn được duyệt.',
                  ),
                ],
              )
            else ...[
              TextField(
                key: const ValueKey('partner'),
                controller: _partner,
                onChanged: (_) => setState(() {}), // the error goes as soon as there is text
                maxLength: 20,
                decoration: InputDecoration(
                  labelText: 'MSSV của bạn muốn hoán đổi',
                  errorText: _tried && _partner.text.trim().isEmpty ? 'Nhập MSSV.' : null,
                ),
              ),
              const Text(
                'Hai phòng phải cùng giá. Bạn kia thấy tên, giường và lý do của bạn, và phải đồng ý trước khi quản lý duyệt.',
              ),
            ],
            TextField(
              key: const ValueKey('reason'),
              controller: _reason,
              onChanged: (_) => setState(() {}), // the error goes as soon as there is text
              maxLength: 500,
              maxLines: 3,
              decoration: InputDecoration(
                labelText: 'Lý do',
                errorText: _tried && _reason.text.trim().isEmpty ? 'Nhập lý do.' : null,
              ),
            ),
            FilledButton(onPressed: widget.store.busy ? null : _send, child: const Text('Gửi đơn')),
          ],
        ),
      ),
    ),
  );
}
