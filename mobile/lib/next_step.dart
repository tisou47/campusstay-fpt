import 'format.dart';
import 'models.dart';

/// The bottom tabs, in order.
enum AppTab { home, registration, room, invoices }

/// The one thing to do next; [tab] is where, null when there is nothing to do.
typedef NextStep = ({String title, AppTab? tab});

/// Done on its own screen, not on a tab.
const NextStep refundAccountStep = (title: 'Nhập số tài khoản nhận tiền hoàn', tab: null);

/// The first case that fits (slice 17 spec 4.1).
NextStep nextStep(
  Registration registration,
  List<Invoice> invoices,
  MyRoom room,
  List<MyStay> stays, {
  bool accountNeeded = false,
}) {
  final leave = stays.map((s) => s.mustLeave).nonNulls.firstOrNull;
  if (leave != null) return (title: leave.title, tab: AppTab.room);
  final current = registration.current;
  if (current != null && current.pending) {
    return (title: 'Thanh toán trước ${formatVn(current.holdExpiresAt)}', tab: AppTab.registration);
  }
  // The app shows what was loaded, so the time of the load is "now".
  final now = registration.now;
  final answerBy = [
    for (final s in stays) ...[
      if (s.canDisputeStatement(now)) s.reviewDueAt!,
      for (final d in s.sharedDamages)
        if (d.canDispute(now)) d.dueAt,
    ],
  ]..sort();
  if (answerBy.isNotEmpty) return (title: 'Xem và xác nhận trước ${formatVn(answerBy.first)}', tab: AppTab.room);
  // Before invoices: these cost money, or are settled without the student, within days.
  if (stays.any((s) => s.status == 'OVERSTAY')) {
    return (title: 'Bạn đang ở quá hạn, hãy trả phòng', tab: AppTab.room);
  }
  final reportDue = stays.map((s) => s.reportDueAt).nonNulls.firstOrNull;
  if (reportDue != null) {
    return (title: 'Nộp biên bản nhận phòng trước ${formatVn(reportDue)}', tab: AppTab.room);
  }
  final owed = invoices.where((i) => i.payment != null).length;
  if (owed > 0) return (title: 'Bạn còn $owed hóa đơn chưa trả', tab: AppTab.invoices);
  if (stays.any((s) => s.checkInAllowed)) return (title: 'Nhận phòng', tab: AppTab.room);
  if (current?.status == 'PAID_WAITING_ALLOCATION' || room.status == 'WAITING') {
    return (title: 'Đang chờ xếp phòng', tab: AppTab.room);
  }
  // Before the current room: the renewal window lasts days, and missing it loses the bed.
  final renewing = registration.phase == 'RENEWAL';
  final renewal = registration.renewal;
  final open = renewing
      ? renewal != null && (renewal.eligible || registration.oldTypeOpen)
      : registration.phase == 'REGISTRATION' && registration.roomTypes.isNotEmpty;
  if (open && registration.eligible && !registration.lowCredit && current == null) {
    final closesAt = registration.phaseClosesAt;
    return (
      title: renewing && renewal!.eligible && closesAt != null
          ? 'Gia hạn giường trước ${formatVn(closesAt)}'
          : 'Đăng ký phòng',
      tab: AppTab.registration,
    );
  }
  if (accountNeeded) return refundAccountStep;
  if (room.status == 'ALLOCATED') {
    return (
      title: 'Phòng của bạn: ${room.buildingName}, phòng ${room.roomNumber}, giường ${room.bedLabel}',
      tab: AppTab.room,
    );
  }
  return (title: 'Hiện không có việc cần làm', tab: null);
}
