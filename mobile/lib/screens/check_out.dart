import 'package:material_ui/material_ui.dart';

import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'record.dart';

/// What leaving [stay] means, before the check-out record. Nothing is sent from here: record and check-out are one
/// request (slice 17 spec 4.6).
class CheckOutScreen extends StatelessWidget {
  const CheckOutScreen(this.store, this.stay, {super.key});

  final StudentStore store;
  final MyStay stay;

  /// Back from the record leads to the room, not here again.
  void _record(BuildContext context, String kind) => Navigator.pushReplacement(
    context,
    MaterialPageRoute<void>(builder: (_) => RecordScreen(store, stay, make: kind)),
  );

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: ScreenTitle('Trả phòng ${stay.room}')),
    body: SingleChildScrollView(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 12,
        children: [
          if (stay.renewedSameBed)
            const Notice(NoticeKind.warning, 'Bạn đã gia hạn giường này, ở tiếp thì không cần trả phòng'),
          if (stay.reportDueAt != null)
            Notice(
              NoticeKind.warning,
              'Bạn chưa nộp biên bản nhận phòng',
              description:
                  'Trả phòng bây giờ thì hệ thống coi như lúc nhận mọi đồ đều tốt. Đồ hỏng từ trước có thể '
                  'bị tính cho bạn.',
              action: OutlinedButton(
                onPressed: () => _record(context, 'CHECK_IN'),
                child: const Text('Nộp biên bản nhận phòng trước'),
              ),
            ),
          const Section(
            title: 'Khi nộp biên bản trả phòng',
            children: [
              Text('• Ngày rời phòng là hôm nay.'),
              Text('• Mã cửa bị ẩn ngay.'),
              Text('• Bạn không quay lại được phòng này.'),
              Text('Hãy dọn hết đồ, rồi chụp ảnh phòng. Nhân viên sẽ kiểm tra lại sau khi bạn nộp.'),
            ],
          ),
          FilledButton(onPressed: () => _record(context, 'CHECK_OUT'), child: const Text('Lập biên bản trả phòng')),
        ],
      ),
    ),
  );
}
