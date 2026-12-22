import 'package:app/models.dart';
import 'package:app/next_step.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  NextStep step(
    String registration, {
    String invoices = 'invoices_empty',
    String room = 'room_none',
    List<Map<String, dynamic>> stays = const [],
    bool accountNeeded = false,
  }) => nextStep(
    Registration.fromJson(fixture(registration)),
    [for (final i in fixture(invoices)) Invoice.fromJson(i)],
    MyRoom.fromJson(fixture(room)),
    [for (final s in stays) MyStay.fromJson(s)],
    accountNeeded: accountNeeded,
  );

  test('thiếu số tài khoản nhận hoàn: sau gia hạn và đăng ký, trước phòng đang ở', () {
    expect(step('registration_renewal', accountNeeded: true).title, startsWith('Gia hạn'));
    expect(step('registration_waiting', accountNeeded: true).title, 'Đang chờ xếp phòng');
    expect(step('registration_closed', room: 'room_checked_in', accountNeeded: true), refundAccountStep);
  });

  test('ở quá hạn, rồi biên bản nhận phòng: trước hóa đơn, sau đơn chờ thanh toán', () {
    final overstay = stay({'status': 'OVERSTAY'});
    final due = nextStay({'status': 'CHECKED_IN', 'reportDueAt': '2027-01-03T01:00:00Z'});
    var s = step('registration_closed', invoices: 'invoices_utility', room: 'room_checked_in', stays: [due, overstay]);
    expect((s.title, s.tab), ('Bạn đang ở quá hạn, hãy trả phòng', AppTab.room));
    s = step('registration_closed', invoices: 'invoices_utility', room: 'room_checked_in', stays: [due]);
    expect((s.title, s.tab), ('Nộp biên bản nhận phòng trước 03/01/2027 08:00', AppTab.room));
    s = step('registration_renewal_pending', stays: [overstay]);
    expect(s.tab, AppTab.registration);
  });

  test('bảng kê và bồi thường dùng chung: sau đơn chờ thanh toán, trước quá hạn; lấy hạn sớm nhất', () {
    final review = {...fixture('stays_review')[0] as Map<String, dynamic>, 'reviewDueAt': '2026-11-08T01:00:00Z'};
    final shared = fixture('stays_shared')[0] as Map<String, dynamic>;
    final overstay = stay({'status': 'OVERSTAY'});
    const at = 'Xem và xác nhận trước';
    var s = step('registration_open', invoices: 'invoices_utility', stays: [overstay, review]);
    expect((s.title, s.tab), ('$at 08/11/2026 08:00', AppTab.room));
    // the roommate's share is due first, 06/11 08:03; it is 06/11 08:00 now
    s = step('registration_open', stays: [review, shared]);
    expect(s.title, '$at 06/11/2026 08:03');
    expect(step('registration_renewal_pending', stays: [review]).tab, AppTab.registration);

    // answered by this student, or too late: nothing left to answer
    for (final done in [
      {...review, 'disputedAt': '2026-11-06T00:00:00Z', 'disputed': true},
      {...review, 'reviewDueAt': '2026-11-06T01:00:00Z'},
      {
        ...shared,
        'sharedDamages': [
          <String, dynamic>{...shared['sharedDamages'][0], 'disputed': true},
        ],
      },
    ]) {
      expect(step('registration_open', stays: [done]).title, isNot(startsWith(at)));
    }
    // only a roommate disputed: this student may still answer
    expect(
      step(
        'registration_open',
        stays: [
          {...review, 'disputedAt': '2026-11-06T00:00:00Z'},
        ],
      ).title,
      startsWith(at),
    );
  });

  test('tới ngày nhận phòng: sau hóa đơn, trước chờ xếp phòng và đăng ký', () {
    final ready = nextStay({'checkInAllowed': true});
    expect(step('registration_open', invoices: 'invoices_utility', stays: [ready]).tab, AppTab.invoices);
    for (final registration in ['registration_open', 'registration_waiting']) {
      final s = step(registration, room: 'room_assigned', stays: [ready]);
      expect((s.title, s.tab), ('Nhận phòng', AppTab.room));
    }
    expect(step('registration_closed', room: 'room_assigned', stays: [nextStay()]).title, startsWith('Phòng của bạn'));
  });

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

  test('4. trong đợt và chưa có đơn, kể cả khi đang có giường kỳ này', () {
    final renewal = step('registration_renewal', room: 'room_checked_in');
    expect((renewal.title, renewal.tab), ('Gia hạn giường trước 05/11/2026 17:00', AppTab.registration));
    expect(step('registration_open', room: 'room_checked_in').title, 'Đăng ký phòng');
    expect(step('registration_open').tab, AppTab.registration);

    final lostBed = fixture('registration_renewal')..['renewal']['eligible'] = false;
    expect(
      nextStep(Registration.fromJson(lostBed), [], MyRoom.fromJson(fixture('room_checked_in')), []).title,
      'Đăng ký phòng',
    );
  });

  test('không mời việc không làm được: điểm thấp, hoặc loại phòng cũ chưa mở', () {
    String title(Map<String, dynamic> reg) =>
        nextStep(Registration.fromJson(reg), [], MyRoom.fromJson(fixture('room_none')), []).title;
    const nothing = 'Hiện không có việc cần làm';
    expect(title(fixture('registration_open')..['creditScore'] = 45), nothing);
    expect(title(fixture('registration_renewal')..['creditScore'] = 45), nothing);
    expect(title(fixture('registration_open')..['roomTypes'] = []), nothing);
    final lostBed = fixture('registration_renewal')..['renewal']['eligible'] = false;
    lostBed['roomTypes'].removeAt(0);
    expect(title(lostBed), nothing);
  });

  test('5. đã có giường và không còn gì để đăng ký', () {
    final s = step('registration_closed', room: 'room_checked_in');
    expect((s.title, s.tab), ('Phòng của bạn: Tòa A, phòng 101, giường B2', AppTab.room));
  });

  test('6. đợt gia hạn không dành cho mình, hoặc không có gì', () {
    final s = step('registration_renewal_not_for_me');
    expect((s.title, s.tab), ('Hiện không có việc cần làm', null));
    final reg = fixture('registration_open')..['eligible'] = false;
    expect(
      nextStep(Registration.fromJson(reg), [], MyRoom.fromJson(fixture('room_none')), []).title,
      'Hiện không có việc cần làm',
    );
  });

  test('quyết định rời ký túc xá đứng trước mọi việc, tới khi đã trả phòng', () {
    Map<String, dynamic> decided(String status, {bool overdue = false}) => stay({
      'status': status,
      'termination': {'reason': 'DISCIPLINE', 'note': 'Vi phạm nội quy', 'leaveBy': '2026-11-10', 'overdue': overdue},
    });
    var s = step('registration_renewal_pending', invoices: 'invoices_utility', stays: [decided('CHECKED_IN')]);
    expect((s.title, s.tab), ('Bạn phải rời ký túc xá trước hết ngày 10/11/2026', AppTab.room));
    for (final status in ['CHECKED_IN', 'OVERSTAY']) {
      s = step('registration_closed', stays: [decided(status, overdue: true)]);
      expect(s.title, 'Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay');
    }
    for (final status in ['CHECKOUT_PENDING', 'CHECKOUT_REVIEW']) {
      expect(step('registration_closed', invoices: 'invoices_utility', stays: [decided(status)]).tab, AppTab.invoices);
    }
  });
}
