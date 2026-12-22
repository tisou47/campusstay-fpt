import 'dart:io';

import 'package:app/labels.dart';
import 'package:flutter_test/flutter_test.dart';

const _backend = '../backend/src/main';

List<String> _javaEnum(String path) {
  final source = File('$_backend/java/vn/edu/fpt/campusstay/$path.java').readAsStringSync();
  final body = RegExp(r'public enum \w+ \{([^;}]*)').firstMatch(source)![1]!;
  return RegExp(r'\b[A-Z][A-Z_]+\b').allMatches(body).map((m) => m[0]!).toList();
}

/// The newest `bookings_status_check` across the migrations.
List<String> _bookingStatuses() {
  int version(File f) => int.parse(RegExp(r'V(\d+)__').firstMatch(f.path)![1]!);
  final files =
      Directory('$_backend/resources/db/migration')
          .listSync()
          .whereType<File>()
          .where((f) => f.readAsStringSync().contains('ADD CONSTRAINT bookings_status_check'))
          .toList()
        ..sort((a, b) => version(a).compareTo(version(b)));
  final check = RegExp(r'ADD CONSTRAINT bookings_status_check CHECK \(status IN\s*\(([^)]*)\)')
      .firstMatch(files.last.readAsStringSync())![1]!;
  return RegExp(r"'([A-Z_]+)'").allMatches(check).map((m) => m[1]!).toList();
}

void main() {
  void covers(String name, List<String> Function() codes, Map<String, String> labels, String known) =>
      test('mọi $name của backend đều có nhãn', () {
        expect(codes(), contains(known));
        expect(codes().where((c) => !labels.containsKey(c)), isEmpty);
      });

  covers('trạng thái đơn', () => _javaEnum('registration/ApplicationStatus'), applicationStatus, 'LATE_PAYMENT_HOLD');
  covers('loại đơn', () => _javaEnum('registration/ApplicationType'), applicationType, 'RENEWAL');
  covers('trạng thái hóa đơn', () => _javaEnum('payment/InvoiceStatus'), invoiceStatus, 'PARTIALLY_PAID');
  covers('kết quả giao dịch', () => _javaEnum('payment/TransactionResult'), transactionResult, 'UNMATCHED');
  covers('trạng thái học', () => _javaEnum('student/AcademicStatus'), academicStatus, 'RESERVED');
  covers('giới tính', () => _javaEnum('common/Gender'), gender, 'FEMALE');
  covers('tình trạng tài sản', () => _javaEnum('operations/InspectionService'), condition, 'MISSING');
  covers('trạng thái ở', _bookingStatuses, bookingStatus, 'OVERSTAY');

  test('loại tin: đủ như backend, cùng chữ với web', () {
    final java = File('../backend/src/main/java/vn/edu/fpt/campusstay/announcement/AnnouncementService.java')
        .readAsStringSync();
    final codes = RegExp(r'"([A-Z|]+)"\) String category').firstMatch(java)![1]!.split('|');
    expect(announcementCategory.keys, unorderedEquals(codes));
    final web = File('../frontend/src/lib/announcement.ts').readAsStringSync();
    announcementCategory.forEach((code, label) => expect(web, contains("$code: '$label'")));
  });

  test('trạng thái lạ nhắc cập nhật', () {
    expect(labelOf(applicationStatus, 'NEW_ONE'), 'Trạng thái khác, hãy cập nhật ứng dụng');
    expect(labelOf(applicationStatus, 'CANCELLED'), 'Đã hủy');
  });

  test('hóa đơn hủy mà đã trả tiền là đang hoàn', () {
    expect(invoiceStatusLabel('CANCELLED', 500000), 'Đã hủy — hoàn tiền');
    expect(invoiceStatusLabel('CANCELLED', 0), 'Đã hủy');
    expect(invoiceStatusLabel('PAID', 500000), 'Đã thanh toán');
  });
}
