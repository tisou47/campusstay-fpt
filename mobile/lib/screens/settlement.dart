import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'record.dart';
import 'refund_account.dart';

void openSettlement(BuildContext context, StudentStore store, MyStay stay) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => SettlementScreen(store, stay)));

/// Why the statement of [stay] waits for the manager; null when nobody disputes it. A roommate's dispute holds it too.
String? disputeText(MyStay stay) => switch (stay) {
  MyStay(disputed: true) => 'Đang khiếu nại, chờ quản lý quyết định',
  MyStay(disputedAt: _?) => 'Bạn cùng phòng đang khiếu nại, chờ quản lý quyết định',
  _ => null,
};

/// The statement of a check-out and the student's answer to it (slice 17 spec 4.7).
class SettlementScreen extends StatefulWidget {
  const SettlementScreen(this.store, this.stay, {super.key});

  final StudentStore store;

  /// As it was when opened; what can be done now comes from the store.
  final MyStay stay;

  @override
  State<SettlementScreen> createState() => _SettlementScreenState();
}

class _SettlementScreenState extends State<SettlementScreen> {
  StudentSettlement? _settlement;

  /// Null until loaded.
  List<RefundStep>? _steps;
  ApiException? _error;
  List<MyStay>? _seen;
  int _request = 0;

  /// The amounts shown are the latest: an answer settles on the server's numbers, so none is taken on older ones.
  bool _current = false;

  StudentStore get _store => widget.store;

  @override
  void initState() {
    super.initState();
    _seen = _store.stays;
    _store.addListener(_follow);
    _load();
  }

  @override
  void dispose() {
    _store.removeListener(_follow);
    super.dispose();
  }

  /// Every reload of the store (after a write, back from the background, pulled down) reloads this too.
  void _follow() {
    if (identical(_store.stays, _seen)) return;
    _seen = _store.stays;
    if (_seen != null) _load();
  }

  Future<void> _load() async {
    final mine = ++_request;
    _current = false;
    StudentSettlement? settlement;
    List<RefundStep>? steps;
    ApiException? error;
    try {
      settlement = await _store.settlement(widget.stay.bookingId);
      steps = await _store.refundProgress(widget.stay.bookingId);
    } on ApiException catch (e) {
      error = e;
    }
    if (!mounted || mine != _request) return;
    setState(() {
      _error = error;
      if (error != null) return;
      _settlement = settlement;
      _steps = steps;
      _current = true;
    });
  }

  Future<void> _accept() async {
    if (await confirm(context, 'Quyết toán ngay theo bảng kê này? Sau đó không khiếu nại được nữa.', 'Đồng ý') &&
        mounted) {
      await runWrite(context, () => _store.accept(widget.stay.bookingId), 'Đã quyết toán');
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: ScreenTitle('Trả phòng ${widget.stay.room}')),
    body: ListenableBuilder(
      listenable: _store,
      builder: (context, _) {
        final stay = _store.stay(widget.stay.bookingId);
        final settlement = _settlement;
        return StoreList(
          _store,
          loaded: _steps != null || _error != null,
          children: () => [
            if (_error != null)
              Notice(
                NoticeKind.error,
                'Không tải được bảng kê.',
                description: _error!.message,
                action: TextButton(onPressed: _load, child: const Text('Thử lại')),
              ),
            if (settlement != null) ...[
              _Statement(settlement),
              _ChargedItems(_store, settlement),
              if (_current && stay?.reviewDueAt != null) _answer(stay!),
            ],
            if (_steps != null) _Progress(_store, _steps!, settlement, disputed: stay?.disputed ?? false),
            OutlinedButton(
              onPressed: () => openRecord(context, _store, widget.stay),
              child: const Text('Xem biên bản'),
            ),
          ],
        );
      },
    ),
  );

  Widget _answer(MyStay stay) {
    final due = stay.reviewDueAt!;
    final clock = _store.serverClock;
    if (clock == null) return const SizedBox.shrink();
    return Countdown(
      clock,
      target: due,
      onExpire: _store.refreshAll,
      builder: (now) {
        final held = disputeText(stay);
        final open = stay.canDisputeStatement(now);
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            if (held != null)
              Notice(
                NoticeKind.info,
                held,
                description: open ? 'Bạn cũng không đồng ý thì khiếu nại trước ${formatVn(due)}.' : null,
              )
            else if (open)
              Notice(
                NoticeKind.warning,
                'Trả lời trước ${formatVn(due)}',
                description: 'Không trả lời thì hệ thống tự quyết toán theo bảng kê này.',
              )
            else
              const Notice(NoticeKind.info, 'Đã hết hạn trả lời, hệ thống đang quyết toán'),
            if (held == null && open)
              FilledButton(onPressed: _store.busy ? null : _accept, child: const Text('Đồng ý')),
            if (open)
              OutlinedButton(
                onPressed: _store.busy ? null : () => openDispute(context, _store, stay),
                child: const Text('Khiếu nại'),
              ),
          ],
        );
      },
    );
  }
}

/// Where the student's money is (slice 17 spec 4.8).
class _Progress extends StatelessWidget {
  const _Progress(this.store, this.steps, this.settlement, {required this.disputed});

  final StudentStore store;
  final List<RefundStep> steps;
  final StudentSettlement? settlement;

  /// By this student.
  final bool disputed;

  @override
  Widget build(BuildContext context) {
    final nothing = settlement != null && settlement!.current.received == 0;
    final settled = settlement?.settled ?? false;
    final sent = steps.any((s) => s.code == 'REFUNDED' && s.at != null);
    String label(RefundStep s) => switch (s.code) {
      // The server's step does not say whose dispute it is; its time is when the dispute was sent.
      'DISPUTED' when settled => 'Có khiếu nại',
      'DISPUTED' when !disputed => 'Bạn cùng phòng đang khiếu nại',
      'REFUNDED' when settled && nothing => 'Không có tiền hoàn cần chuyển',
      _ => s.label,
    };
    return Section(
      title: 'Tiến độ hoàn tiền',
      children: [
        for (final s in steps)
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            spacing: 8,
            children: [
              s.at == null
                  ? Icon(Icons.radio_button_unchecked, color: NoticeKind.info.foreground, semanticLabel: 'Chưa tới')
                  : Icon(Icons.check_circle, color: NoticeKind.success.foreground, semanticLabel: 'Đã tới'),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(label(s)),
                    // The accountant enters the day of the transfer, not the time.
                    if (s.at != null) Text(s.code == 'REFUNDED' ? formatVn(s.at!).split(' ').first : formatVn(s.at!)),
                  ],
                ),
              ),
            ],
          ),
        if (store.missingAccount && !sent && !nothing) MissingAccountNotice(store),
      ],
    );
  }
}

/// A statement from before the deposit was dropped (BR-TT-03) keeps its lines, or they would not add up.
class _Statement extends StatelessWidget {
  const _Statement(this.settlement);

  final StudentSettlement settlement;

  @override
  Widget build(BuildContext context) {
    final StudentSettlement(:settled, :current) = settlement;
    if (current.deposit == 0) return _withoutDeposit(settled, current);
    final days = _days(current);
    // Someone staying next term keeps the deposit: what they owe is invoiced, not taken from it.
    final minus = current.continuing ? formatVnd : (num amount) => formatVnd(0 - amount);
    return Section(
      title: settled ? 'Bảng kê cuối' : 'Bảng kê trả phòng',
      children: [
        InfoRow(current.continuing ? 'Tiền cọc, giữ lại cho kỳ sau' : 'Tiền cọc', formatVnd(current.deposit)),
        InfoRow(current.continuing ? 'Tiền bồi thường' : 'Trừ bồi thường', minus(current.damage)),
        InfoRow('${current.continuing ? 'Tiền' : 'Trừ tiền'} ở quá hạn$days', minus(current.overstay)),
        if (!current.continuing) InfoRow('Trừ điện nước, chênh lệch phòng chưa trả', minus(current.unpaidUtility)),
        InfoRow('Hoàn tiền phòng', formatVnd(current.roomRefund)),
        const Divider(height: 8),
        InfoRow.widget(
          'Số thực nhận',
          Text(formatVnd(current.received), style: const TextStyle(fontWeight: FontWeight.bold)),
        ),
        if (current.invoiced > 0)
          Notice(
            NoticeKind.warning,
            'Còn thiếu ${formatVnd(current.invoiced)}, ${settled ? 'đã' : 'sẽ'} thành hóa đơn',
          ),
      ],
    );
  }

  static String _days(Settlement s) => s.overstayDays > 0 ? ' (${s.overstayDays} ngày)' : '';

  /// The room money comes back in full; damage and overstay are invoiced.
  static Widget _withoutDeposit(bool settled, Settlement current) => Section(
    title: settled ? 'Bảng kê cuối' : 'Bảng kê trả phòng',
    children: [
      InfoRow('Hoàn tiền phòng', formatVnd(current.roomRefund)),
      InfoRow.widget(
        'Số thực nhận',
        Text(formatVnd(current.received), style: const TextStyle(fontWeight: FontWeight.bold)),
      ),
      const Divider(height: 8),
      InfoRow('Tiền bồi thường', formatVnd(current.damage)),
      InfoRow('Tiền ở quá hạn${_days(current)}', formatVnd(current.overstay)),
      if (current.invoiced > 0)
        Notice(
          settled ? NoticeKind.info : NoticeKind.warning,
          settled
              ? '${formatVnd(current.invoiced)} đã thành hóa đơn, xem ở mục Hóa đơn'
              : 'Bạn cần trả ${formatVnd(current.invoiced)}, sẽ thành hóa đơn riêng',
        ),
    ],
  );
}

/// What the student pays for, as the staff confirmed it.
class _ChargedItems extends StatelessWidget {
  const _ChargedItems(this.store, this.settlement);

  final StudentStore store;
  final StudentSettlement settlement;

  @override
  Widget build(BuildContext context) {
    final StudentSettlement(:charged, :photoIds) = settlement;
    if (charged.isEmpty && photoIds.isEmpty) return const SizedBox.shrink();
    return Section(
      title: 'Đồ bị tính là hỏng hoặc mất',
      children: [
        if (charged.isEmpty) const Text('Không có.'),
        for (final i in charged) ...[
          Text('${i.name}: ${labelOf(condition, i.condition)}', style: const TextStyle(fontWeight: FontWeight.bold)),
          if (settlement.waived(i)) const Text('Được miễn, không tính tiền'),
          if (i.note != null) Text(i.note!),
        ],
        if (photoIds.isNotEmpty) ...[const Text('Ảnh nhân viên chụp'), Photos(store, photoIds)],
      ],
    );
  }
}

/// The student's shares of shared things found broken when a roommate left: nothing to accept, only to dispute.
class SharedDamages extends StatelessWidget {
  const SharedDamages(this.store, this.stay, {super.key});

  final StudentStore store;
  final MyStay stay;

  @override
  Widget build(BuildContext context) {
    final now = store.serverClock?.now;
    return Section(
      title: 'Bồi thường đồ dùng chung',
      children: [
        Text(
          'Phòng ${stay.room}: bạn cùng phòng trả phòng và có đồ dùng chung bị hỏng hoặc mất. Không cần bấm đồng ý: '
          'không khiếu nại thì phần của bạn thành hóa đơn.',
        ),
        for (final d in stay.sharedDamages) ...[
          const Divider(height: 8),
          Text(d.itemName, style: const TextStyle(fontWeight: FontWeight.bold)),
          InfoRow('Tổng tiền', formatVnd(d.total)),
          InfoRow('Phần của bạn', formatVnd(d.amount)),
          Text(
            d.disputed
                ? 'Đang khiếu nại, chờ quản lý quyết định'
                : d.canDispute(now)
                ? 'Khiếu nại trước ${formatVn(d.dueAt)}'
                : 'Đã hết hạn khiếu nại',
          ),
        ],
        if (stay.sharedDamages.any((d) => d.canDispute(now)))
          OutlinedButton(
            onPressed: store.busy ? null : () => openDispute(context, store, stay),
            child: const Text('Khiếu nại'),
          ),
      ],
    );
  }
}

void openDispute(BuildContext context, StudentStore store, MyStay stay) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => DisputeScreen(store, stay.bookingId)));

const _minReason = 20;
const _maxReason = 2000;

/// One dispute covers everything still open for the booking: its statement and its shares of shared things.
class DisputeScreen extends StatefulWidget {
  const DisputeScreen(this.store, this.bookingId, {super.key});

  final StudentStore store;
  final int bookingId;

  @override
  State<DisputeScreen> createState() => _DisputeScreenState();
}

class _DisputeScreenState extends State<DisputeScreen> {
  String _reason = '';

  Future<void> _send() async {
    final sent = await runWrite(context, () => widget.store.dispute(widget.bookingId, _reason), 'Đã gửi khiếu nại');
    // Still mounted while it slides out after Back: a second pop would close the screen below.
    if (sent && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Khiếu nại')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        final StudentStore(:busy, serverClock: clock) = widget.store;
        // Null after a lost write: unknown until reloaded.
        final stay = widget.store.stay(widget.bookingId);
        final about = [
          if (stay != null) ...[
            if (stay.canDisputeStatement(clock?.now)) 'Bảng kê trả phòng của bạn',
            for (final d in stay.sharedDamages)
              if (d.canDispute(clock?.now)) '${d.itemName}, phần của bạn ${formatVnd(d.amount)}',
          ],
        ];
        // The same characters the server counts (UTF-16), so an emoji is two.
        final length = _reason.length;
        return StoreList(
          widget.store,
          loaded: true,
          children: () => [
            if (about.isNotEmpty)
              Section(
                title: 'Khiếu nại gửi cho mọi khoản đang chờ của bạn',
                children: [for (final a in about) Text('• $a')],
              )
            else if (stay != null && !busy)
              const Notice(NoticeKind.info, 'Không còn khoản nào để khiếu nại'),
            TextField(
              key: const ValueKey('reason'),
              minLines: 4,
              maxLines: 10,
              decoration: InputDecoration(
                labelText: 'Vì sao bạn không đồng ý?',
                helperText: '$length ký tự (ít nhất $_minReason, nhiều nhất ${formatNumber(_maxReason)})',
                helperMaxLines: 2,
              ),
              onChanged: (text) => setState(() => _reason = text.trim()),
            ),
            const Text(
              'Quản lý ký túc xá xem lại biên bản, ảnh và lý do của bạn rồi quyết định. Đó là quyết định cuối.',
            ),
            FilledButton(
              onPressed: busy || about.isEmpty || length < _minReason || length > _maxReason ? null : _send,
              child: const Text('Gửi khiếu nại'),
            ),
          ],
        );
      },
    ),
  );
}
