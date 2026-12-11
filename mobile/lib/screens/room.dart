import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// Room, bed, roommates and transfers of the term. Inspection records and refunds are still on the web only.
class RoomScreen extends StatelessWidget {
  const RoomScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) {
    final room = store.room;
    return StoreList(
      store,
      loaded: room != null,
      children: () => switch (room!.status) {
        'NONE' => const [Notice(NoticeKind.info, 'Bạn chưa có phòng trong kỳ nào')],
        'WAITING' => [
          Section(
            title: 'Kỳ ${room.termName}',
            children: const [
              Notice(
                NoticeKind.info,
                'Đang chờ xếp phòng',
                description: 'Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn.',
              ),
            ],
          ),
        ],
        'ALLOCATED' => _allocated(room),
        _ => [Notice(NoticeKind.info, labelOf(const {}, room.status))],
      },
    );
  }

  List<Widget> _allocated(MyRoom room) => [
    Section(
      title: 'Phòng của tôi — kỳ ${room.termName}',
      children: [
        InfoRow('Tòa', '${room.buildingName}'),
        InfoRow('Phòng', '${room.roomNumber} (tầng ${room.floor}, ${room.roomTypeName})'),
        InfoRow('Giường', '${room.bedLabel}'),
        InfoRow.widget('Nhận phòng', StatusTag(_stayLabel(room), room.bookingStatus ?? '')),
      ],
    ),
    Section(
      title: 'Bạn cùng phòng (${room.roommates.length})',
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
      Section(title: 'Lịch sử đổi phòng trong kỳ', children: [for (final stay in room.history) _stay(stay)]),
  ];

  static String _stayLabel(MyRoom room) => switch (room.bookingStatus) {
    'ASSIGNED' => 'Chưa nhận phòng — mang CCCD/thẻ sinh viên tới quầy KTX',
    'CHECKED_IN' when room.checkInDate != null => 'Đã nhận phòng ngày ${formatDate(room.checkInDate!)}',
    final status => labelOf(bookingStatus, status ?? ''),
  };

  static Widget _stay(Stay stay) {
    final dates = [
      if (stay.checkInDate != null) 'Vào ${formatDate(stay.checkInDate!)}',
      if (stay.checkOutDate != null) 'Ra ${formatDate(stay.checkOutDate!)}',
    ];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            Text(stay.room, style: const TextStyle(fontWeight: FontWeight.bold)),
            StatusTag(labelOf(bookingStatus, stay.status), stay.status),
          ],
        ),
        if (dates.isNotEmpty) Text(dates.join(' · ')),
        if (stay.note != null) Text(stay.note!),
      ],
    );
  }
}
