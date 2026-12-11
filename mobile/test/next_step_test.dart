import 'package:app/models.dart';
import 'package:app/next_step.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  NextStep step(String registration, {String invoices = 'invoices_empty', String room = 'room_none'}) => nextStep(
    Registration.fromJson(fixture(registration)),
    [for (final i in fixture(invoices)) Invoice.fromJson(i)],
    MyRoom.fromJson(fixture(room)),
  );

  test('1. đơn chờ thanh toán đứng trước mọi việc khác', () {
    final s = step('registration_renewal_pending', invoices: 'invoices_utility', room: 'room_checked_in');
    expect(s.title, 'Thanh toán trước 04/11/2026 08:00');
    expect(s.tab, AppTab.registration);
  });

  test('2. còn hóa đơn khác chưa trả, kể cả khi đang chờ xếp phòng', () {
    final s = step('registration_waiting', invoices: 'invoices_utility', room: 'room_waiting');
    expect((s.title, s.tab), ('Bạn còn 1 hóa đơn chưa trả', AppTab.invoices));
  });

  test('hóa đơn đã trả hoặc đã hủy không tính', () {
    expect(step('registration_waiting', invoices: 'invoices_cancelled').title, 'Đang chờ xếp phòng');
    expect(step('registration_waiting', invoices: 'invoices_paid').title, 'Đang chờ xếp phòng');
  });

  test('3. chờ xếp phòng, kể cả khi đang ở phòng kỳ trước', () {
    final s = step('registration_waiting', room: 'room_checked_in');
    expect((s.title, s.tab), ('Đang chờ xếp phòng', AppTab.room));
    expect(step('registration_closed', room: 'room_waiting').title, 'Đang chờ xếp phòng');
  });

  test('4. đã có giường, đứng trước đợt đăng ký', () {
    final s = step('registration_renewal', room: 'room_checked_in');
    expect((s.title, s.tab), ('Phòng của bạn: Tòa A, phòng 101, giường B2', AppTab.room));
  });

  test('5. trong đợt và chưa có đơn', () {
    final s = step('registration_open');
    expect((s.title, s.tab), ('Đăng ký phòng', AppTab.registration));
    expect(step('registration_renewal').title, 'Đăng ký phòng');
  });

  test('6. đợt gia hạn không dành cho mình, hoặc không có gì', () {
    final s = step('registration_renewal_not_for_me');
    expect((s.title, s.tab), ('Hiện không có việc cần làm', null));
    final reg = fixture('registration_open')..['eligible'] = false;
    expect(
      nextStep(Registration.fromJson(reg), [], MyRoom.fromJson(fixture('room_none'))).title,
      'Hiện không có việc cần làm',
    );
  });
}
