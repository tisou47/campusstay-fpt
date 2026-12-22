import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

const _guestStatus = {
  'NOT_ARRIVED': 'Chưa tới',
  'INSIDE': 'Đang ở trong',
  'OVERDUE': 'Quá giờ',
  'LEFT': 'Đã ra',
  'NO_SHOW': 'Không đến',
};

/// "09:00–11:00" in Vietnam time.
String _slotTime(DateTime start, DateTime end) => '${formatVn(start).substring(11)}–${formatVn(end).substring(11)}';

String? _whyNot(StudentStore store, FamilyDay d) {
  final now = store.serverClock?.now;
  if (now != null && now.isAfter(d.registrationClosesAt)) return 'Đã hết hạn đăng ký';
  if (d.slots.every((s) => s.remaining == 0)) return 'Các khung giờ đã hết chỗ';
  return null;
}

/// "Ngày gia đình" in the room screen (đặc tả 2026-12-23 §5.2). Nothing without a day, or from an older server.
List<Widget> familyDaySections(BuildContext context, StudentStore store) => [
  for (final d in store.familyDays ?? const <FamilyDay>[])
    Section(
      title: 'Ngày gia đình',
      children: [
        Text('${d.title} · ${formatDate(d.heldOn)}', style: const TextStyle(fontWeight: FontWeight.bold)),
        Text('Nơi tiếp: ${d.area} · Tòa ${d.buildingCodes.join(', ')}'),
        if (d.note case final note?) Text(note),
        if (d.cancelReason case final reason?)
          Notice(NoticeKind.warning, 'Ngày gia đình đã bị hủy', description: 'Lý do: $reason'),
        if (d.registration case final r?) ...[
          Text('Khung giờ của bạn: ${_slotTime(r.startsAt, r.endsAt)}'),
          for (final g in r.guests)
            Wrap(
              spacing: 8,
              runSpacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text(
                  g.fullName ?? 'Đã xóa tên',
                  style: TextStyle(fontWeight: g.fullName == null ? null : FontWeight.bold),
                ),
                if (g.relationship != null) Text('${g.relationship} · ${g.birthYear}'),
                StatusTag(_guestStatus[g.status] ?? g.status, g.status),
              ],
            ),
          if (r.canCancel)
            OutlinedButton(
              onPressed: store.busy
                  ? null
                  : () async {
                      if (await confirm(context, 'Hủy đăng ký người thân cho ngày này?', 'Hủy đăng ký') &&
                          context.mounted) {
                        await runWrite(context, () => store.cancelFamily(d.id), 'Đã hủy đăng ký');
                      }
                    },
              child: const Text('Hủy đăng ký'),
            ),
        ] else if (d.canRegister) ...[
          Text('Hạn đăng ký: ${formatVn(d.registrationClosesAt)}'),
          FilledButton(
            onPressed: () =>
                Navigator.push(context, MaterialPageRoute<void>(builder: (_) => FamilyDayScreen(store, d))),
            child: const Text('Đăng ký người thân'),
          ),
        ] else if (d.cancelReason == null)
          if (_whyNot(store, d) case final why?) Text(why),
      ],
    ),
];

class _Guest {
  final name = TextEditingController();
  final relationship = TextEditingController();
  final year = TextEditingController();

  /// The server checks the rest: an adult, free places, the deadline.
  bool get valid {
    final n = name.text.trim().length;
    return n >= 2 && n <= 100 && relationship.text.trim().isNotEmpty && RegExp(r'^\d{4}$').hasMatch(year.text.trim());
  }

  Map<String, Object> toJson() => {
    'fullName': name.text.trim(),
    'relationship': relationship.text.trim(),
    'birthYear': int.parse(year.text.trim()),
  };

  void dispose() {
    name.dispose();
    relationship.dispose();
    year.dispose();
  }
}

/// Register relatives for one slot of a family day.
class FamilyDayScreen extends StatefulWidget {
  const FamilyDayScreen(this.store, this.day, {super.key});

  final StudentStore store;
  final FamilyDay day;

  @override
  State<FamilyDayScreen> createState() => _FamilyDayScreenState();
}

class _FamilyDayScreenState extends State<FamilyDayScreen> {
  final _guests = [_Guest()];
  int? _slotId;

  @override
  void dispose() {
    for (final g in _guests) {
      g.dispose();
    }
    super.dispose();
  }

  Future<void> _send() async {
    final body = {
      'slotId': _slotId!,
      'guests': [for (final g in _guests) g.toJson()],
    };
    final sent = await runWrite(
      context,
      () => widget.store.registerFamily(widget.day.id, body),
      'Đã đăng ký người thân',
    );
    if (sent && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: ScreenTitle('Đăng ký người thân · ${formatDate(widget.day.heldOn)}')),
      body: ListenableBuilder(
        listenable: widget.store,
        builder: (context, _) {
          // The places left as last loaded, not as when the screen was opened.
          final day = widget.store.familyDays?.where((d) => d.id == widget.day.id).firstOrNull ?? widget.day;
          return StoreList(
            widget.store,
            loaded: true,
            children: () => [
              const Text('Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).'),
              const Text('Khung giờ', style: TextStyle(fontWeight: FontWeight.bold)),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final s in day.slots)
                    ChoiceChip(
                      label: Text(
                        '${_slotTime(s.startsAt, s.endsAt)} · ${s.remaining == 0 ? 'hết chỗ' : 'còn ${s.remaining} chỗ'}',
                      ),
                      selected: _slotId == s.id,
                      onSelected: s.remaining == 0 ? null : (_) => setState(() => _slotId = s.id),
                    ),
                ],
              ),
              for (final (i, g) in _guests.indexed) ...[
                Row(
                  children: [
                    Expanded(
                      child: Text('Người thân ${i + 1}', style: const TextStyle(fontWeight: FontWeight.bold)),
                    ),
                    if (_guests.length > 1)
                      TextButton(
                        onPressed: () => setState(() => _guests.removeAt(i).dispose()),
                        child: const Text('Bỏ'),
                      ),
                  ],
                ),
                TextField(
                  key: ValueKey('guest-$i-name'),
                  controller: g.name,
                  maxLength: 100,
                  decoration: const InputDecoration(labelText: 'Họ tên', helperText: 'Từ 2 đến 100 ký tự'),
                  onChanged: (_) => setState(() {}),
                ),
                TextField(
                  key: ValueKey('guest-$i-relationship'),
                  controller: g.relationship,
                  maxLength: 40,
                  decoration: const InputDecoration(labelText: 'Quan hệ (bố, mẹ…)'),
                  onChanged: (_) => setState(() {}),
                ),
                TextField(
                  key: ValueKey('guest-$i-year'),
                  controller: g.year,
                  maxLength: 4,
                  keyboardType: TextInputType.number,
                  decoration: const InputDecoration(labelText: 'Năm sinh'),
                  onChanged: (_) => setState(() {}),
                ),
              ],
              Text('Tối đa ${day.maxGuests} người, ít nhất một người từ 18 tuổi.'),
              OutlinedButton(
                onPressed: _guests.length >= day.maxGuests ? null : () => setState(() => _guests.add(_Guest())),
                child: const Text('Thêm người thân'),
              ),
              FilledButton(
                onPressed: widget.store.busy || _slotId == null || !_guests.every((g) => g.valid) ? null : _send,
                child: const Text('Đăng ký'),
              ),
            ],
          );
        },
      ),
    );
  }
}
