import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:app/screens/camera.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;

  final photo = File('test/rotated.jpg').readAsBytesSync();
  final checkIn = {...fixture('records_check_in')[0] as Map<String, dynamic>, 'bookingId': 16};
  final checkOut = {...checkIn, 'kind': 'CHECK_OUT', 'createdAt': '2027-01-02T09:00:00Z'};

  setUp(() {
    var shots = 0;
    server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [stay()]
      ..data['/me/bookings/16/inspections'] = [checkIn];
    for (final id in ['p1', 'p2', ...checkIn['photoIds']]) {
      server.data['/files/$id'] = http.Response.bytes(photo, 200);
    }
    takePhoto = (context, store, {required stay, required kind, itemCode}) async {
      expect(kind, 'CHECK_OUT');
      return 'p${++shots}';
    };
    addTearDown(() => takePhoto = openCamera);
  });

  /// Everything fine and two overview photos.
  Future<void> fill(WidgetTester tester) async {
    for (var i = 0; i < tester.widgetList(find.text('Tất cả Tốt')).length; i++) {
      await tester.ensureVisible(find.text('Tất cả Tốt').at(i));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Tất cả Tốt').at(i));
      await tester.pumpAndSettle();
    }
    await tapText(tester, 'Chụp ảnh toàn cảnh');
    await tapText(tester, 'Chụp ảnh toàn cảnh');
  }

  Future<void> openForm(WidgetTester tester) async {
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Trả phòng');
    await tapText(tester, 'Lập biên bản trả phòng');
  }

  testWidgets('nói rõ hậu quả; quay lại thì không gửi gì', (tester) async {
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Trả phòng');
    expect(find.textContaining('Ngày rời phòng là hôm nay'), findsOneWidget);
    expect(find.textContaining('Mã cửa bị ẩn ngay'), findsOneWidget);
    expect(find.textContaining('không quay lại được'), findsOneWidget);
    expect(find.textContaining('đã gia hạn giường này'), findsNothing);
    expect(find.textContaining('biên bản nhận phòng'), findsNothing);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('Trả phòng'), findsOneWidget);
    expect(server.writes, isEmpty);
  });

  testWidgets('đã gia hạn đúng giường này thì cảnh báo', (tester) async {
    server.data['/me/stays'] = [
      stay({'renewedSameBed': true}),
    ];
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Trả phòng');
    expect(find.text('Bạn đã gia hạn giường này, ở tiếp thì không cần trả phòng'), findsOneWidget);
  });

  testWidgets('chưa nộp biên bản nhận thì cảnh báo, có nút đi nộp trước', (tester) async {
    server.data['/me/stays'] = [
      stay({'reportDueAt': '2026-12-10T03:00:00Z'}),
    ];
    server.data['/me/bookings/16/inspections'] = [];
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Trả phòng');
    expect(find.textContaining('mọi đồ đều tốt'), findsOneWidget);
    await tapText(tester, 'Nộp biên bản nhận phòng trước');
    expect(find.text('Biên bản nhận phòng'), findsOneWidget);
    // back leads to the room, not to the warning
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('Trả phòng'), findsOneWidget);
    expect(server.writes, isEmpty);
  });

  testWidgets('hiện tình trạng lúc nhận ở từng mục', (tester) async {
    await openForm(tester);
    expect(find.text('Biên bản trả phòng'), findsOneWidget);
    Finder item(String code, String text) =>
        find.descendant(of: find.byKey(ValueKey('item-$code')), matching: find.text(text));
    expect(item('CURTAIN', 'Lúc nhận: Hỏng (Rèm rách một góc)'), findsOneWidget);
    expect(item('BED', 'Lúc nhận: Tốt'), findsOneWidget);
  });

  testWidgets('đơn chuyển kỳ không có biên bản nhận: để trống, không lỗi', (tester) async {
    server.data['/me/bookings/16/inspections'] = [];
    await openForm(tester);
    expect(find.text('Biên bản trả phòng'), findsOneWidget);
    expect(find.textContaining('Lúc nhận'), findsNothing);
  });

  testWidgets('trả phòng: một yêu cầu; thẻ thành Chờ kiểm tra, hết nút mã cửa và trả phòng', (tester) async {
    await openForm(tester);
    await fill(tester);
    await tapText(tester, 'Nộp biên bản và trả phòng');
    expect(find.text('Nộp rồi không sửa được và không quay lại phòng được. Trả phòng?'), findsOneWidget);
    await tapText(tester, 'Không');
    expect(server.writes, isEmpty);
    server.onWrite = (_) {
      server.data['/me/stays'] = [
        stay({'status': 'CHECKOUT_PENDING', 'checkOutDate': '2027-01-02'}),
      ];
      server.data['/me/bookings/16/inspections'] = [checkIn, checkOut];
      return jsonResponse(checkOut, 201);
    };
    await tapText(tester, 'Nộp biên bản và trả phòng');
    await tester.tap(find.widgetWithText(FilledButton, 'Trả phòng'));
    await tester.pumpAndSettle();
    final sent = server.writes.single;
    expect((sent.method, FakeServer.path(sent)), ('POST', '/me/bookings/16/check-out'));
    final body = jsonDecode(utf8.decode(sent.bodyBytes)) as Map;
    expect(body.keys, unorderedEquals(['items', 'overviewPhotoIds']));
    expect(body['items'], hasLength(17));
    expect(find.text('Đã trả phòng'), findsOneWidget);
    expect(find.text('Biên bản trả phòng'), findsOneWidget);
    expect(find.text('Nộp biên bản và trả phòng'), findsNothing);
    // no account yet: asked for now, while they wait for the money
    await tapText(tester, 'Nhập số tài khoản nhận tiền hoàn');
    expect(find.text('Chọn ngân hàng'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('Nhân viên sẽ kiểm tra phòng'), findsOneWidget);
    expect(find.text('Xem mã cửa'), findsNothing);
    expect(find.text('Trả phòng'), findsNothing);
  });

  testWidgets('trả phòng xong mà đã có số tài khoản thì không mời nhập', (tester) async {
    server.data['/me/refund-account'] = fixture('account');
    await openForm(tester);
    await fill(tester);
    server.onWrite = (_) {
      server.data['/me/bookings/16/inspections'] = [checkIn, checkOut];
      return jsonResponse(checkOut, 201);
    };
    await tapText(tester, 'Nộp biên bản và trả phòng');
    await tester.tap(find.widgetWithText(FilledButton, 'Trả phòng'));
    await tester.pumpAndSettle();
    expect(find.text('Đã trả phòng'), findsOneWidget);
    expect(find.text('Nhập số tài khoản nhận tiền hoàn'), findsNothing);
  });

  // R5: TC-030
  testWidgets('ở quá hạn vẫn trả được', (tester) async {
    server.data['/me/stays'] = [
      stay({'status': 'OVERSTAY'}),
    ];
    await openForm(tester);
    await fill(tester);
    expect(enabled(tester, 'Nộp biên bản và trả phòng'), isTrue);
  });

  testWidgets('mất mạng lúc gửi: tải lại mới cho bấm tiếp, không gửi lần hai', (tester) async {
    await openForm(tester);
    await fill(tester);
    server.down = true;
    await tapText(tester, 'Nộp biên bản và trả phòng');
    await tester.tap(find.widgetWithText(FilledButton, 'Trả phòng'));
    await tester.pumpAndSettle();
    expect(server.writes, hasLength(1));
    expect(find.text('Nộp biên bản và trả phòng'), findsNothing);
    // it had arrived after all
    server
      ..down = false
      ..data['/me/bookings/16/inspections'] = [checkIn, checkOut];
    await tapText(tester, 'Thử lại');
    expect(find.text('Biên bản trả phòng'), findsOneWidget);
    expect(find.text('Nộp biên bản và trả phòng'), findsNothing);
    expect(server.writes, hasLength(1));
  });

  for (final ok in [true, false]) {
    testWidgets('gửi xong mà tải lại chậm (${ok ? 'nhận được' : 'bị từ chối'}): không bấm gửi lần hai được', (
      tester,
    ) async {
      await openForm(tester);
      await fill(tester);
      final slow = Completer<Object>();
      server.onWrite = (_) {
        server.data['/me/bookings/16/inspections'] = slow.future;
        return ok ? jsonResponse(checkOut, 201) : jsonResponse({'code': 'INVALID_STATE', 'message': 'Không được'}, 409);
      };
      await tapText(tester, 'Nộp biên bản và trả phòng');
      await tester.tap(find.widgetWithText(FilledButton, 'Trả phòng'));
      await tester.pump(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));
      expect(find.text('Nộp biên bản và trả phòng'), findsNothing);
      slow.complete(ok ? [checkIn, checkOut] : [checkIn]);
      await tester.pumpAndSettle();
      expect(find.text('Nộp biên bản và trả phòng'), ok ? findsNothing : findsOneWidget);
      expect(server.writes, hasLength(1));
    });
  }

  testWidgets('chưa tới lúc hoặc đã trả thì không có nút Trả phòng', (tester) async {
    server.data['/me/stays'] = [
      stay({'status': 'CHECKOUT_REVIEW', 'reviewDueAt': '2027-01-05T03:00:00Z'}),
      nextStay({'bookingId': 40}),
    ];
    await openApp(tester, server, tab: 'Phòng');
    expect(find.text('Trả phòng'), findsNothing);
  });

  testWidgets('rộng 360, cỡ chữ 1,3 không tràn', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    server.data['/me/stays'] = [
      stay({'renewedSameBed': true, 'reportDueAt': '2026-12-10T03:00:00Z'}),
    ];
    await openApp(tester, server, tab: 'Phòng', size: const Size(360, 640));
    await tapText(tester, 'Trả phòng');
    await tapText(tester, 'Lập biên bản trả phòng');
    expect(find.text('Biên bản trả phòng'), findsOneWidget);
  });
}
