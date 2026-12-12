import 'package:material_ui/material_ui.dart';

import '../labels.dart';
import '../student_store.dart';
import '../widgets.dart';

class ProfileScreen extends StatelessWidget {
  const ProfileScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Hồ sơ của tôi')),
    body: ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final p = store.profile;
        return StoreList(
          store,
          loaded: p != null,
          children: () => [
            Section(
              children: [
                InfoRow('MSSV', p!.studentCode),
                InfoRow('Họ tên', p.fullName),
                InfoRow('Email', p.email),
                InfoRow('Giới tính', labelOf(gender, p.gender)),
                InfoRow('Khóa', p.cohort ?? '—'),
                InfoRow('Ngành', p.major ?? '—'),
                InfoRow('Trạng thái học tập', labelOf(academicStatus, p.academicStatus)),
              ],
            ),
            const Text('Thông tin sai? Hãy liên hệ Ban quản lý KTX để được sửa.'),
          ],
        );
      },
    ),
  );
}
