import 'format.dart';
import 'models.dart';

/// The bottom tabs, in order.
enum AppTab { home, registration, room, invoices }

/// The one thing to do next; [tab] is where, null when there is nothing to do.
typedef NextStep = ({String title, AppTab? tab});

/// The first case that fits (spec 4.2).
NextStep nextStep(Registration registration, List<Invoice> invoices, MyRoom room) {
  final current = registration.current;
  if (current != null && current.pending) {
    return (title: 'Thanh toán trước ${formatVn(current.holdExpiresAt)}', tab: AppTab.registration);
  }
  final owed = invoices.where((i) => i.payment != null).length;
  if (owed > 0) return (title: 'Bạn còn $owed hóa đơn chưa trả', tab: AppTab.invoices);
  if (current?.status == 'PAID_WAITING_ALLOCATION' || room.status == 'WAITING') {
    return (title: 'Đang chờ xếp phòng', tab: AppTab.room);
  }
  // Before the current room: the renewal window lasts days, and missing it loses the bed.
  final renewing = registration.phase == 'RENEWAL';
  if ((renewing ? registration.renewal != null : registration.phase == 'REGISTRATION') &&
      registration.eligible &&
      current == null) {
    final closesAt = registration.phaseClosesAt;
    return (
      title: renewing && registration.renewal!.eligible && closesAt != null
          ? 'Gia hạn giường trước ${formatVn(closesAt)}'
          : 'Đăng ký phòng',
      tab: AppTab.registration,
    );
  }
  if (room.status == 'ALLOCATED') {
    return (
      title: 'Phòng của bạn: ${room.buildingName}, phòng ${room.roomNumber}, giường ${room.bedLabel}',
      tab: AppTab.room,
    );
  }
  return (title: 'Hiện không có việc cần làm', tab: null);
}
