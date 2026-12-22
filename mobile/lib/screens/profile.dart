import 'package:material_ui/material_ui.dart';

import '../banks.dart';
import '../labels.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'privacy.dart';
import 'refund_account.dart';

class ProfileScreen extends StatelessWidget {
  const ProfileScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Hồ sơ của tôi')),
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
            if (store.refundAccount case final account?)
              Section(
                title: 'Số tài khoản nhận tiền hoàn',
                children: [
                  InfoRow('Ngân hàng', bankName(account.bankBin)),
                  InfoRow('Số tài khoản', account.accountNo),
                  InfoRow('Chủ tài khoản', account.holderName),
                  OutlinedButton(
                    onPressed: () => openRefundAccount(context, store),
                    child: const Text('Sửa số tài khoản'),
                  ),
                ],
              )
            else if (store.missingAccount)
              OutlinedButton(
                onPressed: () => openRefundAccount(context, store),
                child: const Text('Nhập số tài khoản nhận tiền hoàn'),
              ),
            const Text('Thông tin sai? Hãy liên hệ Ban quản lý KTX để được sửa.'),
            ...privacySections(context, store),
          ],
        );
      },
    ),
  );
}
