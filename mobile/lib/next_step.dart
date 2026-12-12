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
  if (room.status == 'ALLOCATED') {
    return (
      title: 'Phòng của bạn: ${room.buildingName}, phòng ${room.roomNumber}, giường ${room.bedLabel}',
      tab: AppTab.room,
    );
  }
  final open = registration.phase == 'REGISTRATION' || registration.phase == 'RENEWAL' && registration.renewal != null;
  if (open && registration.eligible && current == null) return (title: 'Đăng ký phòng', tab: AppTab.registration);
  return (title: 'Hiện không có việc cần làm', tab: null);
}
