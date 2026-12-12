import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../next_step.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'refund_account.dart';
import 'survey.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen(this.store, {super.key, required this.onOpen});

  final StudentStore store;
  final void Function(AppTab) onOpen;

  @override
  Widget build(BuildContext context) {
    final StudentStore(:profile, :registration, :invoices, :room, :stays, :survey) = store;
    return StoreList(
      store,
      loaded: profile != null,
      children: () => [
        Section(title: 'Xin chào, ${profile!.fullName}', children: [Text('MSSV ${profile.studentCode}')]),
        if (registration != null && invoices != null && room != null && stays != null)
          _NextStepCard(
            nextStep(registration, invoices, room, stays, accountNeeded: store.accountNeeded),
            onOpen: onOpen,
            onRefundAccount: () => openRefundAccount(context, store),
          ),
        if (survey != null) _SurveyCard(store, survey),
      ],
    );
  }
}

class _NextStepCard extends StatelessWidget {
  const _NextStepCard(this.step, {required this.onOpen, required this.onRefundAccount});

  final NextStep step;
  final void Function(AppTab) onOpen;
  final VoidCallback onRefundAccount;

  @override
  Widget build(BuildContext context) {
    final tab = step.tab;
    return Section(
      title: 'Việc tiếp theo',
      children: [
        Text(step.title, style: Theme.of(context).textTheme.titleLarge),
        if (tab != null)
          FilledButton(onPressed: () => onOpen(tab), child: const Text('Mở'))
        else if (step == refundAccountStep)
          FilledButton(onPressed: onRefundAccount, child: const Text('Mở')),
      ],
    );
  }
}

class _SurveyCard extends StatelessWidget {
  const _SurveyCard(this.store, this.survey);

  final StudentStore store;
  final Survey survey;

  @override
  Widget build(BuildContext context) {
    final updatedAt = survey.updatedAt;
    return Section(
      title: 'Khảo sát thói quen sinh hoạt',
      children: [
        if (updatedAt == null)
          const Notice(NoticeKind.warning, 'Bạn chưa làm khảo sát. Kết quả dùng để ghép bạn cùng phòng hợp với bạn.')
        else if (survey.missing.isNotEmpty)
          Notice(NoticeKind.info, 'Có câu hỏi mới (${survey.missing.length} câu). Hãy trả lời thêm.')
        else
          Notice(
            NoticeKind.success,
            'Đã làm khảo sát, cập nhật lúc ${formatVn(updatedAt)}. Bạn có thể sửa bất cứ lúc nào.',
          ),
        OutlinedButton(
          onPressed: () => openSurvey(context, store),
          child: Text(updatedAt == null ? 'Làm khảo sát' : 'Xem / sửa khảo sát'),
        ),
      ],
    );
  }
}
