import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Future<void> openStays(
    WidgetTester tester,
    List<Map<String, dynamic>> stays, {
    String room = 'room_checked_in',
  }) async {
    server.data['/me/room'] = fixture(room);
    server.data['/me/stays'] = stays;
    await tester.pumpWidget(const SizedBox()); // a test may open the app more than once
    await openApp(tester, server, tab: 'Phòng');
  }

  Future<void> open(WidgetTester tester, String name, [void Function(dynamic room)? change]) async {
    server.data['/me/stays'] = switch (name) {
      'room_assigned' => [
        nextStay({'bedLabel': 'B4'}),
      ],
      'room_checked_in' => [stay()],
      _ => [],
    };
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
    expect(find.text('Đã xếp, chưa nhận phòng'), findsOneWidget);
    expect(find.text('Được nhận phòng từ 01/01/2027'), findsOneWidget);
    expect(find.text('Nhận phòng'), findsNothing);
    expect(find.text('Bạn cùng phòng kỳ Spring2027 (5)'), findsOneWidget);
    expect(find.text('GD180033 · Khóa K18 · Ngành GD'), findsOneWidget);
    expect(find.text('Lịch sử đổi phòng trong kỳ'), findsNothing);
  });

  for (final (status, label, text) in [
    ('CHECKED_IN', 'Đang ở', 'Đã nhận phòng ngày 07/09/2026'),
    ('OVERSTAY', 'Quá hạn trả phòng', 'Bạn đang ở quá hạn và bị tính thêm tiền mỗi ngày'),
    ('CHECKOUT_PENDING', 'Chờ kiểm tra trả phòng', 'Nhân viên sẽ kiểm tra phòng'),
    ('CHECKOUT_REVIEW', 'Chờ sinh viên xác nhận', 'Bảng kê chờ bạn xác nhận trước 14/12/2026 10:00'),
    ('BRAND_NEW', 'Trạng thái khác, hãy cập nhật ứng dụng', null),
  ]) {
    testWidgets('thẻ phòng $status', (tester) async {
      await openStays(tester, [
        stay({'status': status, 'reviewDueAt': status == 'CHECKOUT_REVIEW' ? '2026-12-14T03:00:00Z' : null}),
      ]);
      expect(find.text(label), findsOneWidget);
      if (text != null) expect(find.text(text), findsOneWidget);
      expect(find.text('Xem mã cửa'), status == 'CHECKED_IN' ? findsOneWidget : findsNothing);
      expect(find.text('Nhận phòng'), findsNothing);
    });
  }

  testWidgets('thẻ phòng: tới ngày nhận, gia hạn đúng giường, đang khiếu nại', (tester) async {
    await openStays(tester, [
      nextStay({'checkInAllowed': true}),
    ], room: 'room_assigned');
    expect(enabled(tester, 'Nhận phòng'), isTrue);
    expect(find.text('Không tự làm được? Mang CCCD/thẻ sinh viên tới quầy KTX.'), findsOneWidget);
    expect(find.textContaining('Được nhận phòng từ'), findsNothing);

    await openStays(tester, [
      nextStay({'rollsOver': true}),
      stay({'renewedSameBed': true}),
    ]);
    expect(find.text('Bạn ở lại giường này, hệ thống tự chuyển kỳ.'), findsOneWidget);
    expect(find.textContaining('Được nhận phòng từ'), findsNothing);
    expect(find.text('Nhận phòng'), findsNothing);

    await openStays(tester, [
      stay({
        'status': 'CHECKOUT_REVIEW',
        'reviewDueAt': '2026-12-14T03:00:00Z',
        'disputedAt': '2026-12-12T03:00:00Z',
        'disputed': true,
      }),
    ]);
    expect(find.text('Đang khiếu nại, chờ quản lý quyết định'), findsOneWidget);
    expect(find.textContaining('chờ bạn xác nhận trước'), findsNothing);
  });

  testWidgets('hai đơn hai kỳ: đang ở đứng trước; đơn cũ ở cuối; đơn hủy không hiện', (tester) async {
    await openStays(tester, [
      nextStay(),
      stay(),
      stay({'bookingId': 3, 'status': 'TRANSFERRED', 'room': 'DOM_B-202', 'checkOutDate': '2026-10-01'}),
      stay({'bookingId': 2, 'status': 'CANCELLED', 'room': 'DOM_B-203'}),
      stay({'bookingId': 1, 'status': 'NO_SHOW', 'room': 'DOM_B-204'}),
      stay({'bookingId': 0, 'status': 'CHECKED_OUT', 'room': 'DOM_B-205', 'termName': 'Summer2026'}),
    ], room: 'room_assigned');
    double y(String text) => tester.getTopLeft(find.text(text)).dy;
    expect(y('Phòng của tôi — kỳ Fall2026'), lessThan(y('Phòng của tôi — kỳ Spring2027')));
    expect(y('Phòng của tôi — kỳ Spring2027'), lessThan(y('Các lần ở trước')));
    expect(y('Các lần ở trước'), lessThan(y('DOM_B-202 / B2')));
    expect(find.text('Summer2026 · Vào 07/09/2026'), findsOneWidget);
    expect(find.text('Fall2026 · Vào 07/09/2026 · Ra 01/10/2026'), findsOneWidget);
    expect(find.textContaining('DOM_B-203'), findsNothing);
    expect(find.textContaining('DOM_B-204'), findsNothing);
    expect(find.text('Bạn cùng phòng kỳ Spring2027 (5)'), findsOneWidget);
  });

  testWidgets('đang ở kỳ này và chờ xếp kỳ sau thì thấy cả hai', (tester) async {
    await openStays(tester, [stay()], room: 'room_waiting');
    expect(find.text('Phòng của tôi — kỳ Fall2026'), findsOneWidget);
    expect(find.text('DOM_A-101'), findsOneWidget);
    expect(find.text('Đang chờ xếp phòng'), findsOneWidget);
  });

  group('nhận phòng', () {
    final ready = nextStay({'checkInAllowed': true});
    final done = nextStay({'status': 'CHECKED_IN', 'checkInDate': '2027-01-02', 'reportDueAt': '2027-01-03T01:00:00Z'});

    testWidgets('hỏi lại, rồi nhận: hiện mã cửa và hạn biên bản', (tester) async {
      await openStays(tester, [ready], room: 'room_assigned');
      server.onWrite = (_) {
        server.data['/me/stays'] = [done];
        return jsonResponse({});
      };
      await tapText(tester, 'Nhận phòng');
      expect(find.text('Nhận phòng DOM_A-303, giường B2?'), findsOneWidget);
      await tapText(tester, 'Không');
      expect(server.writes, isEmpty);
      await tapText(tester, 'Nhận phòng');
      await tapText(tester, 'Nhận');
      expect(FakeServer.path(server.writes.single), '/me/bookings/34/check-in');
      expect(find.text('Đã nhận phòng'), findsOneWidget);
      expect(find.text('Xem mã cửa'), findsOneWidget);
      expect(find.text('Nộp biên bản nhận phòng trước 03/01/2027 08:00'), findsOneWidget);
      expect(find.text('Quá hạn thì hệ thống coi như mọi đồ đều tốt.'), findsOneWidget);
    });

    for (final (code, message) in [
      ('BED_STILL_OCCUPIED', 'Người ở trước chưa trả xong giường này. Liên hệ nhân viên ký túc xá để được hỗ trợ'),
      ('TOO_EARLY', 'Chưa tới ngày nhận phòng: được nhận từ 01/01/2027'),
    ]) {
      testWidgets('máy chủ từ chối: $code', (tester) async {
        await openStays(tester, [ready], room: 'room_assigned');
        server.onWrite = (_) => jsonResponse({'code': code, 'message': message}, 409);
        await tapText(tester, 'Nhận phòng');
        await tapText(tester, 'Nhận');
        expect(find.text(message), findsOneWidget);
        expect(enabled(tester, 'Nhận phòng'), isTrue);
      });
    }

    testWidgets('mất mạng: không gửi lại, không còn nút cũ; tải lại thấy đã nhận', (tester) async {
      await openStays(tester, [ready], room: 'room_assigned');
      server.onWrite = (_) {
        server.data['/me/stays'] = [done]; // the server did get it
        server.down = true;
        throw http.ClientException('reset');
      };
      await tapText(tester, 'Nhận phòng');
      await tapText(tester, 'Nhận');
      expect(find.text('Nhận phòng'), findsNothing);
      server.down = false;
      await tapText(tester, 'Thử lại');
      expect(find.text('Xem mã cửa'), findsOneWidget);
      expect(server.writes, hasLength(1));
    });
  });

  group('mã cửa', () {
    testWidgets('chỉ gọi máy chủ khi bấm xem, tự ẩn sau 30 giây', (tester) async {
      server.data['/me/door-code'] = {'code': '2580', 'message': null};
      await openStays(tester, [stay()]);
      expect(server.reads('/me/door-code'), 0);
      await tapText(tester, 'Xem mã cửa');
      expect(find.text('2580'), findsOneWidget);
      await tester.pump(const Duration(seconds: 28));
      expect(find.text('2580'), findsOneWidget);
      await tester.pump(const Duration(seconds: 3));
      expect(find.text('2580'), findsNothing);
      expect(find.text('Xem mã cửa'), findsOneWidget);
      expect(server.reads('/me/door-code'), 1);
    });

    testWidgets('ẩn khi đổi tab, khi mở màn khác, khi app xuống nền', (tester) async {
      server.data['/me/door-code'] = {'code': '2580', 'message': null};
      await openStays(tester, [stay()]);
      await tapText(tester, 'Xem mã cửa');
      await openTab(tester, 'Trang chủ');
      await openTab(tester, 'Phòng');
      expect(find.text('2580'), findsNothing);

      await tapText(tester, 'Xem mã cửa');
      await tester.tap(find.byTooltip('Tài khoản'));
      await tester.pumpAndSettle();
      await tapText(tester, 'Hồ sơ');
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.text('2580'), findsNothing);

      await tapText(tester, 'Xem mã cửa');
      expect(find.text('2580'), findsOneWidget);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      await tester.pump();
      expect(find.text('2580'), findsNothing);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    });

    testWidgets('mã về khi app đã xuống nền thì không hiện', (tester) async {
      final slow = Completer<Object>();
      server.data['/me/door-code'] = slow.future;
      await openStays(tester, [stay()]);
      await tester.tap(find.text('Xem mã cửa'));
      await tester.pump();
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      slow.complete({'code': '2580', 'message': null});
      await tester.pump();
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(find.text('2580'), findsNothing);
      expect(enabled(tester, 'Xem mã cửa'), isTrue);
    });

    testWidgets('phòng chưa có mã; không còn ở phòng (403)', (tester) async {
      server.data['/me/door-code'] = {'code': null, 'message': 'Liên hệ nhân viên để nhận mã'};
      await openStays(tester, [stay()]);
      await tapText(tester, 'Xem mã cửa');
      expect(find.text('Liên hệ nhân viên để nhận mã'), findsOneWidget);
      const hidden = 'Bạn không còn ở phòng nào nên không xem được mã cửa';
      server.data['/me/door-code'] = jsonResponse({'code': 'DOOR_CODE_HIDDEN', 'message': hidden}, 403);
      await tapText(tester, 'Xem mã cửa');
      expect(find.text(hidden), findsOneWidget);
    });

    testWidgets('hai đơn đang ở thì chỉ đơn mới nhất có nút xem', (tester) async {
      await openStays(tester, [
        nextStay({'status': 'CHECKED_IN', 'checkInDate': '2027-01-02'}),
        stay(),
      ]);
      expect(find.text('Xem mã cửa'), findsOneWidget);
    });
  });

  testWidgets('không có bạn cùng phòng', (tester) async {
    await open(tester, 'room_checked_in', (room) => room['roommates'] = []);
    expect(find.text('Bạn cùng phòng kỳ Fall2026 (0)'), findsOneWidget);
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

  testWidgets('quyết định rời ký túc xá: hạn, lý do, ghi chú, còn nút Trả phòng, không còn Đổi phòng', (tester) async {
    Map<String, dynamic> decided(String status, {bool overdue = false}) => stay({
      'status': status,
      'termination': {'reason': 'DISCIPLINE', 'note': 'Vi phạm nội quy', 'leaveBy': '2026-11-10', 'overdue': overdue},
    });
    await openStays(tester, [decided('CHECKED_IN')]);
    expect(find.text('Bạn phải rời ký túc xá trước hết ngày 10/11/2026'), findsOneWidget);
    expect(find.text('Lý do: Kỷ luật\nVi phạm nội quy'), findsOneWidget);
    expect(find.text('Trả phòng'), findsOneWidget);
    expect(find.text('Đổi phòng'), findsNothing);
    await openStays(tester, [decided('CHECKED_IN', overdue: true)]);
    expect(find.text('Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay'), findsOneWidget);
    await openStays(tester, [decided('CHECKOUT_PENDING')]);
    expect(find.textContaining('rời ký túc xá'), findsNothing);
    await openStays(tester, [stay()]);
    expect(find.text('Đổi phòng'), findsOneWidget);
  });
}
