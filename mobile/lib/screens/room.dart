import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'check_out.dart';
import 'family_day.dart';
import 'late_check_in.dart';
import 'maintenance.dart';
import 'record.dart';
import 'room_change.dart';
import 'settlement.dart';

const _leaving = {'CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'};
const _past = {'CHECKED_OUT', 'TRANSFERRED'};
const _never = {'CANCELLED', 'NO_SHOW'};

/// Every stay of the student with what they can do about it now, then roommates and earlier stays.
class RoomScreen extends StatelessWidget {
  const RoomScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) {
    final StudentStore(:room, :stays) = store;
    return StoreList(store, loaded: room != null && stays != null, children: () => _content(context, room!, stays!));
  }

  List<Widget> _content(BuildContext context, MyRoom room, List<MyStay> stays) {
    final open = stays.where((s) => !_past.contains(s.status) && !_never.contains(s.status));
    final past = stays.where((s) => _past.contains(s.status));
    // The server shows the code of the newest stay only.
    final withCode = stays.where((s) => s.status == 'CHECKED_IN').firstOrNull;
    return [
      for (final s in [
        ...open.where((s) => _leaving.contains(s.status)),
        ...open.where((s) => !_leaving.contains(s.status)),
      ])
        _StayCard(
          key: ValueKey(s.bookingId),
          store,
          s,
          detail: room.status == 'ALLOCATED' && room.termName == s.termName ? room : null,
          doorCode: s == withCode,
        ),
      // A share may outlive the student's own stay.
      for (final s in stays)
        if (s.sharedDamages.isNotEmpty) SharedDamages(store, s),
      if (room.status == 'WAITING')
        Section(
          title: 'Kỳ ${room.termName}',
          children: const [
            Notice(
              NoticeKind.info,
              'Đang chờ xếp phòng',
              description: 'Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn.',
            ),
          ],
        )
      else if (open.isEmpty)
        const Notice(NoticeKind.info, 'Bạn chưa có phòng trong kỳ nào'),
      if (room.status == 'ALLOCATED') ..._roommates(room),
      ...familyDaySections(context, store),
      if (withCode == null && stays.any((s) => _leaving.contains(s.status) || _past.contains(s.status)))
        TextButton(
          onPressed: () => openRoomChange(context, store, living: false),
          child: const Text('Xem đơn đổi phòng cũ'),
        ),
      if (past.isNotEmpty)
        Section(
          title: 'Các lần ở trước',
          children: [
            for (final s in past)
              InkWell(
                onTap: () =>
                    s.status == 'CHECKED_OUT' ? openSettlement(context, store, s) : openRecord(context, store, s),
                child: _stay('${s.room} / ${s.bedLabel}', s.status, [
                  s.termName,
                  ..._dates(s.checkInDate, s.checkOutDate),
                ]),
              ),
          ],
        ),
    ];
  }

  List<Widget> _roommates(MyRoom room) => [
    Section(
      title: 'Bạn cùng phòng kỳ ${room.termName} (${room.roommates.length})',
      children: [
        if (room.roommates.isEmpty) const Text('Hiện chưa có ai.'),
        for (final m in room.roommates)
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(m.fullName, style: const TextStyle(fontWeight: FontWeight.bold)),
              Text('${m.studentCode} · Khóa ${m.cohort ?? '—'} · Ngành ${m.major ?? '—'}'),
            ],
          ),
      ],
    ),
    if (room.history.length > 1)
      Section(
        title: 'Lịch sử đổi phòng trong kỳ',
        children: [
          for (final s in room.history) _stay(s.room, s.status, _dates(s.checkInDate, s.checkOutDate), note: s.note),
        ],
      ),
  ];

  static List<String> _dates(String? from, String? to) => [
    if (from != null) 'Vào ${formatDate(from)}',
    if (to != null) 'Ra ${formatDate(to)}',
  ];

  static Widget _stay(String room, String status, List<String> facts, {String? note}) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Wrap(
        spacing: 8,
        runSpacing: 4,
        children: [
          Text(room, style: const TextStyle(fontWeight: FontWeight.bold)),
          StatusTag(labelOf(bookingStatus, status), status),
        ],
      ),
      if (facts.isNotEmpty) Text(facts.join(' · ')),
      if (note != null) Text(note),
    ],
  );
}

/// One stay that is still open (slice 17 spec 4.2).
class _StayCard extends StatelessWidget {
  const _StayCard(this.store, this.stay, {super.key, required this.detail, required this.doorCode});

  final StudentStore store;
  final MyStay stay;

  /// The room described in full, when it is the one of this stay.
  final MyRoom? detail;
  final bool doorCode;

  Future<void> _checkIn(BuildContext context) async {
    if (await confirm(context, 'Nhận phòng ${stay.room}, giường ${stay.bedLabel}?', 'Nhận') && context.mounted) {
      await runWrite(context, () => store.checkIn(stay.bookingId), 'Đã nhận phòng');
    }
  }

  @override
  Widget build(BuildContext context) {
    final room = detail;
    return Section(
      title: 'Phòng của tôi — kỳ ${stay.termName}',
      children: [
        if (stay.mustLeave case final t?)
          Notice(
            t.overdue ? NoticeKind.error : NoticeKind.warning,
            t.title,
            description: 'Lý do: ${labelOf(terminationReason, t.reason)}\n${t.note}',
          ),
        if (room != null) InfoRow('Tòa', '${room.buildingName}'),
        InfoRow('Phòng', room == null ? stay.room : '${room.roomNumber} (tầng ${room.floor}, ${room.roomTypeName})'),
        InfoRow('Giường', stay.bedLabel),
        InfoRow.widget(
          'Trạng thái',
          Align(alignment: Alignment.centerLeft, child: StatusTag(labelOf(bookingStatus, stay.status), stay.status)),
        ),
        ...switch (stay.status) {
          'ASSIGNED' when stay.rollsOver => const [Text('Bạn ở lại giường này, hệ thống tự chuyển kỳ.')],
          'ASSIGNED' when stay.checkInAllowed => [
            FilledButton(onPressed: store.busy ? null : () => _checkIn(context), child: const Text('Nhận phòng')),
            const Text('Không tự làm được? Mang CCCD/thẻ sinh viên tới quầy KTX.'),
          ],
          'ASSIGNED' => [Text('Được nhận phòng từ ${formatDate(stay.checkInFrom)}')],
          'CHECKED_IN' => [
            if (stay.checkInDate != null) Text('Đã nhận phòng ngày ${formatDate(stay.checkInDate!)}'),
            if (stay.reportDueAt != null)
              Notice(
                NoticeKind.warning,
                'Nộp biên bản nhận phòng trước ${formatVn(stay.reportDueAt!)}',
                description: 'Quá hạn thì hệ thống coi như mọi đồ đều tốt.',
                action: FilledButton(
                  onPressed: () => openRecord(context, store, stay, make: 'CHECK_IN'),
                  child: const Text('Lập biên bản nhận phòng'),
                ),
              ),
            if (doorCode) _DoorCode(store),
          ],
          'OVERSTAY' => const [
            Notice(
              NoticeKind.error,
              'Bạn đang ở quá hạn và bị tính thêm tiền mỗi ngày',
              description: 'Hãy trả phòng sớm. Mã cửa không còn xem được.',
            ),
          ],
          'CHECKOUT_PENDING' => [
            const Text('Nhân viên sẽ kiểm tra phòng'),
            OutlinedButton(
              onPressed: () => openSettlement(context, store, stay),
              child: const Text('Tiến độ hoàn tiền'),
            ),
          ],
          'CHECKOUT_REVIEW' when stay.reviewDueAt != null => [
            Text(disputeText(stay) ?? 'Bảng kê chờ bạn xác nhận trước ${formatVn(stay.reviewDueAt!)}'),
            FilledButton(onPressed: () => openSettlement(context, store, stay), child: const Text('Xem bảng kê')),
          ],
          _ => const <Widget>[],
        },
        if (stay.status == 'ASSIGNED' && !stay.rollsOver) ...lateCheckInRows(context, store, stay),
        if (stay.status == 'CHECKED_IN' || stay.status == 'OVERSTAY')
          OutlinedButton(
            onPressed: () =>
                Navigator.push(context, MaterialPageRoute<void>(builder: (_) => CheckOutScreen(store, stay))),
            child: const Text('Trả phòng'),
          ),
        if (stay.status == 'CHECKED_IN' && stay.mustLeave == null)
          OutlinedButton(onPressed: () => openRoomChange(context, store, living: true), child: const Text('Đổi phòng')),
        if (stay.status == 'CHECKED_IN' || stay.status == 'OVERSTAY')
          OutlinedButton(onPressed: () => openMaintenance(context, store, stay), child: const Text('Sửa chữa')),
        if (stay.status != 'ASSIGNED' && stay.reportDueAt == null)
          TextButton(onPressed: () => openRecord(context, store, stay), child: const Text('Xem biên bản')),
      ],
    );
  }
}

/// The room's door code: asked for only when pressed (each look is logged), never kept, and gone after 30 seconds or as
/// soon as something else is on screen.
class _DoorCode extends StatefulWidget {
  const _DoorCode(this.store);

  final StudentStore store;

  @override
  State<_DoorCode> createState() => _DoorCodeState();
}

class _DoorCodeState extends State<_DoorCode> with WidgetsBindingObserver {
  String? _code;
  String? _message;
  bool _loading = false;
  Timer? _hide;

  bool _foreground = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!(ModalRoute.isCurrentOf(context) ?? true)) _clear();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    _foreground = state == AppLifecycleState.resumed;
    if (!_foreground) setState(_clear);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _hide?.cancel();
    super.dispose();
  }

  void _clear() {
    _hide?.cancel();
    _code = null;
  }

  Future<void> _show() async {
    setState(() {
      _loading = true;
      _message = null;
    });
    String? code;
    String? message;
    try {
      (:code, :message) = await widget.store.doorCode();
    } on ApiException catch (e) {
      message = e.message;
    }
    if (!mounted) return;
    setState(() {
      _loading = false;
      _message = message;
      if (_foreground && (ModalRoute.of(context)?.isCurrent ?? true)) _code = code;
    });
    if (_code != null) _hide = Timer(const Duration(seconds: 30), () => setState(_clear));
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    spacing: 8,
    children: [
      if (_code != null) ...[
        Text(
          _code!,
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.displaySmall?.copyWith(letterSpacing: 6),
        ),
        const Text('Mã cửa tự ẩn sau 30 giây. Đừng đưa mã cho người ngoài phòng.', textAlign: TextAlign.center),
      ] else
        OutlinedButton(onPressed: _loading ? null : _show, child: const Text('Xem mã cửa')),
      if (_message != null) Text(_message!),
    ],
  );
}
