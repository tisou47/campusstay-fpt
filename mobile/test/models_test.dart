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
}
