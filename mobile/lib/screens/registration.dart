import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'invoice_detail.dart';
import 'survey.dart';

const _groupCodeLength = 6;

/// Same cases as the web's RegistrationPage: no term, outside the windows, renewal, new registration, current one.
class RegistrationScreen extends StatefulWidget {
  const RegistrationScreen(this.store, {super.key});

  final StudentStore store;

  @override
  State<RegistrationScreen> createState() => _RegistrationScreenState();
}

class _RegistrationScreenState extends State<RegistrationScreen> {
  bool _showOtherType = false;

  StudentStore get store => widget.store;

  Future<void> _hold(RoomType type) async {
    final choice = await showDialog<_HoldChoice>(context: context, builder: (_) => _HoldDialog(type));
    if (choice == null || !mounted) return;
    await runWrite(context, () => store.hold(type.id, choice.group), null);
  }

  @override
  Widget build(BuildContext context) {
    final reg = store.registration;
    return StoreList(
      store,
      loaded: reg != null,
      children: () => reg!.term == null
          ? const [Notice(NoticeKind.info, 'Hiện chưa có kỳ nào mở đăng ký ký túc xá.')]
          : [
              _PhaseCard(store, reg),
              if (!reg.eligible) const Notice(NoticeKind.error, 'Chỉ sinh viên đang học mới được đăng ký ở ký túc xá.'),
              if (reg.lowCredit && reg.current == null)
                Notice(
                  NoticeKind.error,
                  'Điểm uy tín của bạn là ${reg.creditScore}, '
                  'dưới mức tối thiểu ${reg.creditMinToRegister} để đăng ký ở KTX.',
                ),
              if (!reg.surveyDone)
                Notice(
                  NoticeKind.info,
                  'Bạn chưa làm khảo sát thói quen sinh hoạt. Không bắt buộc, nhưng giúp ghép bạn cùng phòng hợp với bạn.',
                  action: store.survey == null
                      ? null
                      : TextButton(onPressed: () => openSurvey(context, store), child: const Text('Làm khảo sát')),
                ),
              if (reg.current case final app?) _CurrentApplication(store, app) else ..._newApplication(reg),
            ],
    );
  }

  List<Widget> _newApplication(Registration reg) {
    final renewal = reg.renewal;
    final renewing = reg.phase == 'RENEWAL';
    final mayApply = reg.eligible && !reg.lowCredit;
    // In the renewal window only a renewer whose old bed cannot be kept may hold a slot, of that same room type.
    final roomTypes = reg.phase == 'REGISTRATION'
        ? reg.roomTypes
        : renewing && renewal != null && !renewal.eligible && _showOtherType
        ? reg.roomTypes.where((t) => t.id == renewal.roomTypeId)
        : const <RoomType>[];
    return [
      if (renewing && renewal != null)
        renewal.eligible
            ? _renewalCard(reg, renewal)
            : Notice(
                NoticeKind.warning,
                'Không gia hạn được giường ${renewal.bedLabel}: ${renewal.reason}.',
                description: !mayApply
                    ? null
                    : reg.oldTypeOpen
                    ? 'Bạn vẫn được đăng ký mới cùng loại phòng ngay trong đợt gia hạn.'
                    : 'Loại phòng cũ chưa mở ở kỳ này. Đăng ký mới mở lúc ${formatVn(reg.term!.registrationOpenAt!)}.',
                action: mayApply && reg.oldTypeOpen
                    ? TextButton(
                        onPressed: () => setState(() => _showOtherType = true),
                        child: const Text('Đăng ký loại phòng khác'),
                      )
                    : null,
              ),
      if (renewing && renewal == null)
        Notice(
          NoticeKind.info,
          'Đang trong đợt gia hạn, chỉ dành cho sinh viên đang ở kỳ trước. '
          'Đăng ký mới mở lúc ${formatVn(reg.term!.registrationOpenAt!)}.',
        ),
      if (reg.phase == 'REGISTRATION' && reg.roomTypes.isEmpty)
        const Notice(NoticeKind.info, 'Chưa có loại phòng nào mở đăng ký ở kỳ này.'),
      for (final type in roomTypes) _roomTypeCard(reg, type),
    ];
  }

  Widget _renewalCard(Registration reg, Renewal renewal) => Section(
    title: 'Giữ giường hiện tại ${renewal.bedLabel}',
    children: [
      InfoRow('Loại phòng', renewal.roomTypeName),
      InfoRow('Giá cả kỳ', renewal.price == null ? '—' : formatVnd(renewal.price!)),
      FilledButton(
        onPressed: reg.eligible && !reg.lowCredit && !store.busy
            ? () => runWrite(context, store.renew, 'Đã giữ giường cũ cho bạn')
            : null,
        child: const Text('Gia hạn'),
      ),
    ],
  );

  Widget _roomTypeCard(Registration reg, RoomType type) {
    final left = type.remaining > 0;
    return Section(
      title: type.name,
      trailing: Text(formatVnd(type.price), style: const TextStyle(fontWeight: FontWeight.bold)),
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            StatusTag('${type.capacity} giường', ''),
            StatusTag(type.hasAirConditioner ? 'Điều hòa' : 'Quạt', ''),
            StatusTag(left ? 'Còn ${type.remaining} suất' : 'Hết suất', left ? 'ACTIVE' : 'DROPPED'),
          ],
        ),
        if (type.description != null) Text(type.description!),
        FilledButton(
          onPressed: left && reg.eligible && !reg.lowCredit && !store.busy ? () => _hold(type) : null,
          child: const Text('Giữ chỗ'),
        ),
      ],
    );
  }
}

class _PhaseCard extends StatelessWidget {
  const _PhaseCard(this.store, this.reg);

  final StudentStore store;
  final Registration reg;

  @override
  Widget build(BuildContext context) {
    final label = switch (reg.phase) {
      'RENEWAL' => 'Đợt gia hạn',
      'REGISTRATION' => reg.moveInOn == null ? 'Đợt đăng ký mới' : 'Đợt 2',
      _ => null,
    };
    final closesAt = reg.phaseClosesAt;
    final nextOpensAt = reg.nextOpensAt;
    return Section(
      title: 'Đăng ký phòng kỳ ${reg.term!.name}',
      trailing: label == null ? null : StatusTag(label, 'INFO'),
      children: [
        if (label != null && closesAt != null)
          Countdown(
            store.serverClock!,
            target: closesAt,
            onExpire: store.refreshAll,
            builder: (now) => Text('đóng sau ${formatCountdown(closesAt.difference(now))} (${formatVn(closesAt)})'),
          )
        else
          Text(
            'Hiện không trong đợt đăng ký.'
            '${nextOpensAt == null ? '' : ' Đợt tiếp theo mở lúc ${formatVn(nextOpensAt)}.'}',
          ),
        if (reg.moveInOn case final day?)
          Text('Đợt 2, vào ở từ ${formatDate(day)}, giá tính cho số ngày còn lại của kỳ.'),
      ],
    );
  }
}

/// [group] is what the API takes: null, `{create: true}` or `{code: …}`.
typedef _HoldChoice = ({Map<String, Object>? group});

enum _GroupMode { none, create, join }

class _HoldDialog extends StatefulWidget {
  const _HoldDialog(this.type);

  final RoomType type;

  @override
  State<_HoldDialog> createState() => _HoldDialogState();
}

class _HoldDialogState extends State<_HoldDialog> {
  var _mode = _GroupMode.none;
  final _code = TextEditingController();

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    scrollable: true,
    title: Text('Giữ chỗ: ${widget.type.name}'),
    content: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const Text('Bạn muốn ở cùng bạn bè? Nhóm chỉ là mong muốn, ban quản lý sẽ cố xếp các bạn vào cùng phòng.'),
        RadioGroup<_GroupMode>(
          groupValue: _mode,
          onChanged: (mode) => setState(() => _mode = mode!),
          child: const Column(
            children: [
              RadioListTile(value: _GroupMode.none, title: Text('Không theo nhóm')),
              RadioListTile(value: _GroupMode.create, title: Text('Tạo nhóm mới (nhận mã để gửi cho bạn bè)')),
              RadioListTile(value: _GroupMode.join, title: Text('Vào nhóm bằng mã')),
            ],
          ),
        ),
        if (_mode == _GroupMode.join) _GroupCodeField(_code),
      ],
    ),
    actions: [
      TextButton(onPressed: () => Navigator.pop(context), child: const Text('Đóng')),
      ListenableBuilder(
        listenable: _code,
        builder: (context, _) => FilledButton(
          onPressed: _mode == _GroupMode.join && _code.text.length != _groupCodeLength
              ? null
              : () => Navigator.pop<_HoldChoice>(context, (
                  group: switch (_mode) {
                    _GroupMode.none => null,
                    _GroupMode.create => {'create': true},
                    _GroupMode.join => {'code': _code.text},
                  },
                )),
          child: const Text('Giữ chỗ'),
        ),
      ),
    ],
  );
}

class _GroupCodeField extends StatelessWidget {
  const _GroupCodeField(this.controller);

  final TextEditingController controller;

  @override
  Widget build(BuildContext context) => TextField(
    controller: controller,
    decoration: const InputDecoration(labelText: 'Mã nhóm', hintText: 'Mã 6 ký tự'),
    textCapitalization: TextCapitalization.characters,
    autocorrect: false,
    inputFormatters: [
      FilteringTextInputFormatter.deny(RegExp(r'\s')),
      LengthLimitingTextInputFormatter(_groupCodeLength),
      TextInputFormatter.withFunction((_, v) => v.copyWith(text: v.text.toUpperCase())),
    ],
  );
}

class _CurrentApplication extends StatelessWidget {
  const _CurrentApplication(this.store, this.app);

  final StudentStore store;
  final Application app;

  @override
  Widget build(BuildContext context) {
    final canGroup = app.type == 'NEW' && (app.pending || app.status == 'PAID_WAITING_ALLOCATION');
    final group = app.group;
    return Section(
      title: 'Đơn đăng ký của bạn',
      trailing: StatusTag(labelOf(applicationStatus, app.status), app.status),
      children: [
        InfoRow('Loại đơn', labelOf(applicationType, app.type)),
        InfoRow('Loại phòng', app.roomTypeName),
        if (app.bedLabel != null) InfoRow('Giường', app.bedLabel!),
        InfoRow(
          app.moveInOn == null ? 'Giá cả kỳ' : 'Giá từ ngày vào ở',
          app.price == null ? '—' : formatVnd(app.price!),
        ),
        if (app.moveInOn case final day?) InfoRow('Ngày vào ở', formatDate(day)),
        if (app.pending)
          InfoRow.widget(
            'Hạn giữ chỗ',
            Countdown(
              store.serverClock!,
              target: app.holdExpiresAt,
              onExpire: store.refreshAll,
              builder: (now) {
                final left = app.holdExpiresAt.difference(now);
                return Text(
                  '${left > Duration.zero ? 'còn ${formatCountdown(left)}' : 'đã hết hạn'} (${formatVn(app.holdExpiresAt)})',
                );
              },
            ),
          ),
        ?_payment(),
        if (group != null) _GroupCard(store, app, group, canLeave: canGroup) else if (canGroup) _JoinGroup(store, app),
        if (app.pending)
          OutlinedButton(
            onPressed: store.busy
                ? null
                : () async {
                    if (await confirm(context, 'Hủy đơn và trả lại suất?', 'Hủy đơn') && context.mounted) {
                      await runWrite(context, () => store.cancel(app.id), 'Đã hủy đơn');
                    }
                  },
            child: const Text('Hủy đơn'),
          ),
      ],
    );
  }

  /// The invoice while the hold waits for money; afterwards, what paying led to.
  Widget? _payment() {
    switch (app.status) {
      case 'PENDING_PAYMENT':
        final invoice = store.invoices?.where((i) => i.applicationId == app.id).firstOrNull;
        if (invoice == null) {
          return store.invoices == null && store.error == null
              ? const SkeletonBox(height: 120)
              : LoadError(store, 'hóa đơn để thanh toán');
        }
        return Section(
          title: 'Hóa đơn ${invoice.code}',
          trailing: StatusTag(invoiceStatusLabel(invoice.status, invoice.paidAmount), invoice.status),
          children: [InvoiceBody(store, invoice)],
        );
      case 'PAID_WAITING_ALLOCATION':
        return Notice(
          NoticeKind.success,
          'Đã thanh toán',
          description: 'Chờ xếp phòng${app.note == null ? '' : ' — ${app.note}'}',
        );
      case 'ALLOCATED':
        return Notice(
          NoticeKind.success,
          'Đã thanh toán',
          description: app.bedLabel == null ? 'Bạn đã được xếp giường' : 'Bạn giữ giường ${app.bedLabel}',
        );
      case 'LATE_PAYMENT_HOLD':
        return const Notice(
          NoticeKind.warning,
          'Bạn đã trả sau hạn giữ chỗ và loại phòng này đã hết suất',
          description: 'Quản lý KTX sẽ hoàn lại tiền cho bạn.',
        );
      default:
        return null;
    }
  }
}

class _GroupCard extends StatelessWidget {
  const _GroupCard(this.store, this.app, this.group, {required this.canLeave});

  final StudentStore store;
  final Application app;
  final Group group;
  final bool canLeave;

  @override
  Widget build(BuildContext context) => Section(
    title: 'Nhóm',
    trailing: Copyable(group.code, name: 'mã nhóm'),
    children: [
      for (final m in group.members)
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            Text('${m.fullName} (${m.studentCode})'),
            if (m.leader) const StatusTag('Trưởng nhóm', 'RESERVED'),
            StatusTag(
              m.status == 'PENDING_PAYMENT' ? 'Chưa thanh toán' : labelOf(applicationStatus, m.status),
              m.status,
            ),
          ],
        ),
      if (canLeave)
        TextButton(
          onPressed: store.busy
              ? null
              : () async {
                  if (await confirm(context, 'Rời nhóm?', 'Rời nhóm') && context.mounted) {
                    await runWrite(context, () => store.leaveGroup(app.id), 'Đã rời nhóm');
                  }
                },
          child: const Text('Rời nhóm'),
        ),
    ],
  );
}

class _JoinGroup extends StatefulWidget {
  const _JoinGroup(this.store, this.app);

  final StudentStore store;
  final Application app;

  @override
  State<_JoinGroup> createState() => _JoinGroupState();
}

class _JoinGroupState extends State<_JoinGroup> {
  final _code = TextEditingController();

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  Future<void> _send(Map<String, Object> group, String success) =>
      runWrite(context, () => widget.store.joinGroup(widget.app.id, group), success);

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    spacing: 8,
    children: [
      OutlinedButton(
        onPressed: widget.store.busy ? null : () => _send({'create': true}, 'Đã tạo nhóm'),
        child: const Text('Tạo nhóm'),
      ),
      _GroupCodeField(_code),
      ListenableBuilder(
        listenable: _code,
        builder: (context, _) => OutlinedButton(
          onPressed: widget.store.busy || _code.text.length != _groupCodeLength
              ? null
              : () => _send({'code': _code.text}, 'Đã vào nhóm'),
          child: const Text('Vào nhóm'),
        ),
      ),
    ],
  );
}
