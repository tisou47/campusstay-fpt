import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Future<void> open(WidgetTester tester, String name, [void Function(dynamic room)? change]) async {
    server.data['/me/room'] = fixture(name);
    change?.call(server.data['/me/room']);
    await openApp(tester, server, tab: 'Phòng');
  }

  testWidgets('chưa có phòng', (tester) async {
    await open(tester, 'room_none');
    expect(find.text('Bạn chưa có phòng trong kỳ nào'), findsOneWidget);
  });

  testWidgets('đang chờ xếp phòng', (tester) async {
    await open(tester, 'room_waiting');
    expect(find.text('Kỳ Spring2027'), findsOneWidget);
    expect(find.text('Đang chờ xếp phòng'), findsOneWidget);
    expect(find.text('Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn.'), findsOneWidget);
  });

  testWidgets('đã xếp, chưa nhận: tòa, phòng, giường, bạn cùng phòng', (tester) async {
    await open(tester, 'room_assigned');
    expect(find.text('Phòng của tôi — kỳ Spring2027'), findsOneWidget);
    expect(find.text('Tòa A'), findsOneWidget);
    expect(find.text('303 (tầng 3, Phòng 6 người có điều hòa)'), findsOneWidget);
    expect(find.text('B4'), findsOneWidget);
    expect(find.text('Chưa nhận phòng — mang CCCD/thẻ sinh viên tới quầy KTX'), findsOneWidget);
    expect(find.text('Bạn cùng phòng (5)'), findsOneWidget);
    expect(find.text('GD180033 · Khóa K18 · Ngành GD'), findsOneWidget);
    expect(find.text('Lịch sử đổi phòng trong kỳ'), findsNothing);
  });

  testWidgets('đã nhận phòng', (tester) async {
    await open(tester, 'room_checked_in');
    expect(find.text('Đã nhận phòng ngày 07/09/2026'), findsOneWidget);
  });

  for (final (status, label) in [
    ('OVERSTAY', 'Quá hạn trả phòng'),
    ('CHECKOUT_PENDING', 'Chờ kiểm tra trả phòng'),
    ('CHECKOUT_REVIEW', 'Chờ sinh viên xác nhận'),
    ('BRAND_NEW', 'Trạng thái khác, hãy cập nhật ứng dụng'),
  ]) {
    testWidgets('trạng thái ở $status', (tester) async {
      await open(tester, 'room_checked_in', (room) => room['bookingStatus'] = status);
      expect(find.text(label), findsOneWidget);
    });
  }

  testWidgets('không có bạn cùng phòng', (tester) async {
    await open(tester, 'room_checked_in', (room) => room['roommates'] = []);
    expect(find.text('Bạn cùng phòng (0)'), findsOneWidget);
    expect(find.text('Hiện chưa có ai.'), findsOneWidget);
  });

  testWidgets('có đổi phòng trong kỳ', (tester) async {
    await open(tester, 'room_checked_in', (room) {
      final old = {...room['history'][0] as Map<String, dynamic>}
        ..['room'] = 'DOM_B-202 / B1'
        ..['status'] = 'TRANSFERRED'
        ..['checkOutDate'] = '2026-10-01'
        ..['note'] = 'Xin đổi tầng';
      room['history'] = [old, room['history'][0]];
    });
    expect(find.text('Lịch sử đổi phòng trong kỳ'), findsOneWidget);
    expect(find.text('DOM_B-202 / B1'), findsOneWidget);
    expect(find.text('Đã đổi phòng'), findsOneWidget);
    expect(find.text('Vào 07/09/2026 · Ra 01/10/2026'), findsOneWidget);
    expect(find.text('Xin đổi tầng'), findsOneWidget);
  });
}
