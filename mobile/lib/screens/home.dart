import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../next_step.dart';
import '../student_store.dart';
import '../theme.dart';
import '../widgets.dart';
import 'refund_account.dart';
import 'survey.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen(this.store, {super.key, required this.onOpen});

  final StudentStore store;
  final void Function(AppTab) onOpen;

  @override
  Widget build(BuildContext context) {
    final StudentStore(:profile, :registration, :invoices, :room, :stays, :survey, :credit) = store;
    return StoreList(
      store,
      loaded: profile != null,
      children: () => [
        Section(title: 'Xin chào, ${profile!.fullName}', children: [Text('MSSV ${profile.studentCode}')]),
        // The parts arrive one by one: missing without an error is still on its way.
        if (registration != null && invoices != null && room != null && stays != null)
          _NextStepCard(
            nextStep(registration, invoices, room, stays, accountNeeded: store.accountNeeded),
            onOpen: onOpen,
            onRefundAccount: () => openRefundAccount(context, store),
          )
        else
          store.error == null ? const SkeletonBox(height: 120) : LoadError(store, 'việc tiếp theo'),
        if (credit != null) _CreditCard(credit),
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

/// The same words as the web's CreditCard.
class _CreditCard extends StatelessWidget {
  const _CreditCard(this.credit);

  final Credit credit;

  @override
  Widget build(BuildContext context) {
    final Credit(:score, :start, :minToRegister, :violations) = credit;
    final low = score < minToRegister;
    return Section(
      title: 'Điểm uy tín',
      children: [
        Wrap(
          spacing: 12,
          runSpacing: 8,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text('$score / $start', style: figureStyle.copyWith(color: low ? AppColors.error : null)),
            StatusTag(
              low
                  ? 'Điểm của bạn dưới mức tối thiểu $minToRegister nên chưa đăng ký được KTX'
                  : 'Bạn đủ điểm đăng ký ở KTX (tối thiểu $minToRegister)',
              low ? 'DROPPED' : 'ACTIVE',
            ),
          ],
        ),
        if (violations.isEmpty) const Text('Bạn chưa có vi phạm nào.'),
        for (final v in violations) ...[const Divider(height: 8), _violation(v)],
      ],
    );
  }

  Widget _violation(Violation v) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    spacing: 4,
    children: [
      Text(v.content),
      Wrap(
        spacing: 8,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          Text(formatDate(v.occurredOn), style: captionStyle),
          Text('−${v.points} điểm', style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
          v.cancelled ? const StatusTag('Đã hủy', 'CANCELLED') : const StatusTag('Đang tính', 'PENDING_PAYMENT'),
        ],
      ),
      if (v.cancelled) Text('Hủy lúc ${formatVn(v.cancelledAt!)}: ${v.cancelReason}', style: captionStyle),
    ],
  );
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
