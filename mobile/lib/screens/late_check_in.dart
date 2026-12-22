import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

const _minReason = 10;
const _maxReason = 500;

/// What a bed not yet checked in shows about its deadline and a late check-in. Empty from an older server.
List<Widget> lateCheckInRows(BuildContext context, StudentStore store, MyStay stay) {
  final deadline = stay.checkInDeadline;
  final late = stay.lateCheckIn;
  return [
    if (deadline != null) Text('Hạn nhận phòng: ${formatDate(deadline)}'),
    if (late != null)
      ...switch (late.status) {
        'PENDING' => [
          Notice(
            NoticeKind.info,
            'Đang chờ duyệt, xin đến ngày ${formatDate(late.requestedOn!)}',
            description: 'Giường được giữ tới hết ngày bạn xin trong lúc chờ quản lý KTX duyệt.',
          ),
        ],
        'APPROVED' => [Notice(NoticeKind.success, 'Được nhận phòng muộn tới hết ngày ${formatDate(late.approvedOn!)}')],
        'REJECTED' => [
          Notice(NoticeKind.warning, 'Đơn xin nhận phòng muộn bị từ chối', description: 'Lý do: ${late.decisionNote}'),
        ],
        _ => const <Widget>[],
      },
    if (late?.canRequest ?? false)
      OutlinedButton(
        onPressed: () =>
            Navigator.push(context, MaterialPageRoute<void>(builder: (_) => LateCheckInScreen(store, stay))),
        child: const Text('Xin nhận phòng muộn'),
      ),
  ];
}

/// Ask to check in after the deadline: the day of arrival within the allowed days, and why.
class LateCheckInScreen extends StatefulWidget {
  const LateCheckInScreen(this.store, this.stay, {super.key});

  final StudentStore store;
  final MyStay stay;

  @override
  State<LateCheckInScreen> createState() => _LateCheckInScreenState();
}

class _LateCheckInScreenState extends State<LateCheckInScreen> {
  String _reason = '';
  DateTime? _day;

  String get _earliest => widget.stay.lateCheckIn!.earliest!;
  String get _latest => widget.stay.lateCheckIn!.latest!;

  Future<void> _pick() async {
    final first = DateTime.parse(_earliest);
    final day = await showDatePicker(
      context: context,
      firstDate: first,
      lastDate: DateTime.parse(_latest),
      initialDate: _day ?? first,
    );
    if (day != null) setState(() => _day = day);
  }

  Future<void> _send() async {
    final on = _day!.toIso8601String().substring(0, 10);
    final sent = await runWrite(
      context,
      () => widget.store.askLateCheckIn(widget.stay.bookingId, _reason, on),
      'Đã gửi đơn xin nhận phòng muộn',
    );
    if (sent && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Xin nhận phòng muộn')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        // The same characters the server counts (UTF-16), so an emoji is two.
        final length = _reason.length;
        final day = _day;
        return StoreList(
          widget.store,
          loaded: true,
          children: () => [
            Text('Hạn nhận phòng hiện tại: ${formatDate(widget.stay.checkInDeadline!)}'),
            const Text('Mỗi kỳ chỉ xin được một lần, kể cả khi bị từ chối.'),
            Text('Chọn ngày từ ${formatDate(_earliest)} đến ${formatDate(_latest)}'),
            if (day != null) Text('Ngày đến: ${formatDate(day.toIso8601String().substring(0, 10))}'),
            OutlinedButton(onPressed: _pick, child: const Text('Chọn ngày đến')),
            TextField(
              key: const ValueKey('reason'),
              minLines: 3,
              maxLines: 8,
              decoration: InputDecoration(
                labelText: 'Lý do',
                helperText: '$length ký tự (ít nhất $_minReason, nhiều nhất $_maxReason)',
                helperMaxLines: 2,
              ),
              onChanged: (text) => setState(() => _reason = text.trim()),
            ),
            const Text('Quản lý KTX duyệt đơn. Trong lúc chờ, giường được giữ tới hết ngày bạn xin.'),
            FilledButton(
              onPressed: widget.store.busy || day == null || length < _minReason || length > _maxReason ? null : _send,
              child: const Text('Gửi đơn'),
            ),
          ],
        );
      },
    ),
  );
}
