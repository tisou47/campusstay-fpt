import 'dart:io';

import 'package:app/models.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  test('đọc được mọi phản hồi mẫu', () {
    final names = Directory('test/fixtures').listSync().map((f) => f.uri.pathSegments.last.split('.').first);
    expect(names, isNotEmpty);
    for (final name in names) {
      final json = fixture(name);
      switch (name.split('_').first) {
        case 'registration':
          Registration.fromJson(json);
        case 'invoices':
          (json as List).map((i) => Invoice.fromJson(i)).toList();
        case 'room':
          MyRoom.fromJson(json);
        case 'survey':
          Survey.fromJson(json);
        case 'profile':
          Student.fromJson(json);
        case 'credit':
          Credit.fromJson(json);
        case 'stays':
          (json as List).map((i) => MyStay.fromJson(i)).toList();
        case 'catalog':
          Catalog.fromJson(json);
        case 'records':
          (json as List).map((i) => InspectionRecord.fromJson(i)).toList();
        case 'settlement':
          StudentSettlement.fromJson(json);
        case 'progress':
          expect(refundSteps(json), hasLength(5));
        case 'account':
          RefundAccount.fromJson(json);
        case 'refunds': // only whether one waits is read (test/refund_test.dart)
          expect(json, isNotEmpty);
        case 'notifications':
          (json as List).map((i) => AppNotification.fromJson(i)).toList();
        case 'clock':
          ClockInfo.fromJson(json);
        default:
          fail('chưa có lớp cho $name');
      }
    }
  });

  test('đơn giữ chỗ có nhóm', () {
    final reg = Registration.fromJson(fixture('registration_pending_group'));
    expect(reg.now.isUtc, isTrue);
    expect(reg.phase, 'REGISTRATION');
    final app = reg.current!;
    expect(
      (app.status, app.type, app.roomTypeName, app.price),
      ('PENDING_PAYMENT', 'NEW', 'Phòng 6 người có điều hòa', 2000000),
    );
    expect(app.group!.code, hasLength(6));
    expect(app.group!.members.map((m) => (m.studentCode, m.leader)), [('SE200035', true), ('IA180037', false)]);
  });

  test('hóa đơn trả một phần và hóa đơn điện nước', () {
    final partial = Invoice.fromJson(fixture('invoices_partial')[0]);
    expect((partial.amount, partial.paidAmount, partial.remaining), (2500000, 500000, 2000000));
    expect(partial.payment!.content, 'SEVQR ${partial.code}');
    expect(partial.transactions.single.result, 'UNDERPAID');
    final utility = Invoice.fromJson(fixture('invoices_utility')[0]).utility.single;
    expect((utility.waterUsed, utility.nights, utility.amount), (21.6, 30, 82250));
  });

  test('đơn ở: ngày, hạn và phần bồi thường dùng chung', () {
    final json = fixture('stays_checked_in')[0]
      ..['reportDueAt'] = '2026-12-10T03:00:00Z'
      ..['sharedDamages'] = [
        {
          'itemName': 'Điều hòa',
          'total': 8000000,
          'amount': 2000000,
          'dueAt': '2026-12-14T03:00:00Z',
          'disputed': true,
        },
      ];
    final stay = MyStay.fromJson(json);
    expect((stay.room, stay.bedLabel, stay.status, stay.checkInDate), ('DOM_A-101', 'B2', 'CHECKED_IN', '2026-09-07'));
    expect(stay.reportDueAt, DateTime.utc(2026, 12, 10, 3));
    final damage = stay.sharedDamages.single;
    expect((damage.itemName, damage.total, damage.amount, damage.disputed), ('Điều hòa', 8000000, 2000000, true));
  });

  test('biên bản: tách ảnh toàn cảnh khỏi ảnh của từng mục', () {
    final record = InspectionRecord.fromJson(fixture('records_check_in')[0]);
    expect(record.items, hasLength(17));
    expect(record.items.singleWhere((i) => i.condition == 'DAMAGED').note, 'Rèm rách một góc');
    expect((record.itemPhotos['CURTAIN']!.length, record.overviewPhotoIds.length), (1, 2));
    expect(record.overviewPhotoIds, isNot(contains(record.itemPhotos['CURTAIN']!.single)));
  });

  test('trạng thái lạ và trường null không lỗi', () {
    final reg = fixture('registration_pending_group');
    reg['current']
      ..['status'] = 'SOMETHING_NEW'
      ..['price'] = null
      ..['group'] = null;
    expect(Registration.fromJson(reg).current!.status, 'SOMETHING_NEW');
    final none = fixture('registration_open')
      ..['term'] = null
      ..['phase'] = 'CLOSED'
      ..['phaseClosesAt'] = null
      ..['roomTypes'] = [];
    expect(Registration.fromJson(none).term, isNull);
    expect(Invoice.fromJson(fixture('invoices_paid')[0]).payment, isNull);
  });

  test('quyết định rời ký túc xá: máy chủ cũ không gửi vẫn đọc được', () {
    final old = <String, dynamic>{...fixture('stays_checked_in')[0]}..remove('termination');
    expect(MyStay.fromJson(old).termination, isNull);
    final t = MyStay.fromJson({
      ...old,
      'termination': {'reason': 'SCHOOL', 'note': 'Sửa tòa nhà', 'leaveBy': '2026-11-10', 'overdue': true},
    }).termination!;
    expect((t.reason, t.note, t.leaveBy, t.overdue), ('SCHOOL', 'Sửa tòa nhà', '2026-11-10', true));
  });

  test('đợt 2 và nhận phòng muộn: đọc trường mới; máy chủ cũ không gửi vẫn đọc được', () {
    final old = fixture('registration_pending_group');
    expect(Registration.fromJson(old).moveInOn, isNull);
    expect(Registration.fromJson(old).current!.moveInOn, isNull);
    old['moveInOn'] = '2027-01-25';
    (old['current'] as Map)['moveInOn'] = '2027-01-25';
    expect(Registration.fromJson(old).moveInOn, '2027-01-25');
    expect(Registration.fromJson(old).current!.moveInOn, '2027-01-25');

    final stay = MyStay.fromJson(fixture('stays_assigned')[0]);
    expect((stay.checkInDeadline, stay.lateCheckIn), (null, null));
    final late = MyStay.fromJson({
      ...fixture('stays_assigned')[0],
      'moveInOn': '2027-01-04',
      'checkInDeadline': '2027-01-18',
      'lateCheckIn': {
        'canRequest': false,
        'earliest': null,
        'latest': null,
        'status': 'REJECTED',
        'requestedOn': '2027-01-25',
        'approvedOn': null,
        'decisionNote': 'Không có giấy xác nhận',
      },
    });
    expect(late.checkInDeadline, '2027-01-18');
    final l = late.lateCheckIn!;
    expect(
      (l.canRequest, l.status, l.requestedOn, l.decisionNote),
      (false, 'REJECTED', '2027-01-25', 'Không có giấy xác nhận'),
    );
  });

  test('báo đã chuyển khoản: đọc phiếu mới nhất; máy chủ cũ thì không báo được, không có phiếu', () {
    final old = Invoice.fromJson(fixture('invoices_unpaid')[0]);
    expect((old.canReport, old.report), (false, null));
    final r = Invoice.fromJson({
      ...fixture('invoices_unpaid')[0],
      'canReport': true,
      'report': {
        'status': 'REJECTED',
        'amount': 2500000,
        'transferredOn': '2026-11-02',
        'reference': null,
        'rejectReason': 'Không thấy',
        'createdAt': '2026-11-02T03:00:00Z',
        'decidedAt': '2026-11-03T03:00:00Z',
      },
    });
    expect(
      (r.canReport, r.report!.status, r.report!.amount, r.report!.transferredOn, r.report!.reference),
      (true, 'REJECTED', 2500000, '2026-11-02', null),
    );
    expect(r.report!.rejectReason, 'Không thấy');
  });
}
