import 'dart:convert';
import 'dart:io';

import 'package:app/record_draft.dart';
import 'package:app/screens/camera.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  late MemoryStorage storage;
  late List<String?> shots;

  /// What the fake camera gives back, in order; then null (the user went back).
  late List<String?> camera;

  const due = '2026-12-10T03:00:00Z';
  final photo = File('test/rotated.jpg').readAsBytesSync();

  setUp(() {
    storage = MemoryStorage('tok');
    shots = [];
    camera = ['p1', 'p2', 'p3', 'p4'];
    server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [
        stay({'reportDueAt': due}),
      ]
      ..data['/me/bookings/16/inspections'] = [];
    for (final id in ['p1', 'p2', 'p3', 'p4']) {
      server.data['/files/$id'] = http.Response.bytes(photo, 200);
    }
    for (final id in fixture('records_check_in')[0]['photoIds']) {
      server.data['/files/$id'] = http.Response.bytes(photo, 200);
    }
    takePhoto = (context, store, {required stay, required kind, itemCode}) async {
      shots.add(itemCode);
      return camera.isEmpty ? null : camera.removeAt(0);
    };
    addTearDown(() => takePhoto = openCamera);
  });

  Future<void> open(WidgetTester tester, {Size size = const Size(400, 800)}) async {
    await tester.pumpWidget(const SizedBox());
    await openApp(tester, server, tab: 'Phòng', storage: storage, size: size);
    await tapText(tester, 'Lập biên bản nhận phòng');
  }

  Finder inItem(String code, String text) =>
      find.descendant(of: find.byKey(ValueKey('item-$code')), matching: find.text(text));

  Future<void> tapIn(WidgetTester tester, String code, String text) async {
    await tester.ensureVisible(inItem(code, text));
    await tester.pumpAndSettle();
    await tester.tap(inItem(code, text));
    await tester.pumpAndSettle();
  }

  Future<void> allGood(WidgetTester tester) async {
    for (var i = 0; i < tester.widgetList(find.text('Tất cả Tốt')).length; i++) {
      await tester.ensureVisible(find.text('Tất cả Tốt').at(i));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Tất cả Tốt').at(i));
      await tester.pumpAndSettle();
    }
  }

  Future<void> overview(WidgetTester tester, int n) async {
    for (var i = 0; i < n; i++) {
      await tapText(tester, 'Chụp ảnh toàn cảnh');
    }
  }

  /// An air conditioner broken with a note and a photo, the rest fine, two overview photos.
  Future<void> fill(WidgetTester tester) async {
    await tapIn(tester, 'AIR_CON', 'Hỏng');
    await tester.enterText(
      find.descendant(of: find.byKey(const ValueKey('item-AIR_CON')), matching: find.byType(TextFormField)),
      'Không mát',
    );
    await tester.pumpAndSettle();
    await tapIn(tester, 'AIR_CON', 'Chụp ảnh');
    await allGood(tester);
    await overview(tester, 2);
  }

  Map<String, dynamic> record({bool auto = false}) => {
    ...fixture('records_check_in')[0],
    'bookingId': 16,
    if (auto) ...{
      'autoAccepted': true,
      'submittedByRole': 'AUTO',
      'note': 'Tự chốt sau 24 giờ',
      'photoIds': <String>[],
      'itemPhotos': <String, dynamic>{},
      'items': [
        for (final i in fixture('records_check_in')[0]['items']) {...i as Map, 'condition': 'OK', 'note': null},
      ],
    },
  };

  // R5: TC-033
  testWidgets('chưa đủ thì nút Nộp khóa và ghi còn thiếu gì', (tester) async {
    await open(tester);
    expect(enabled(tester, 'Nộp biên bản'), isFalse);
    expect(find.textContaining('Còn 17 mục chưa chọn tình trạng: Giường, Bàn học'), findsOneWidget);
    expect(find.textContaining('Cần thêm 2 ảnh toàn cảnh'), findsOneWidget);
    expect(find.text('Ảnh toàn cảnh phòng (0/2)'), findsOneWidget);
    for (final category in ['Nội thất', 'Thiết bị', 'Chiếu sáng', 'Phòng tắm', 'Hoàn thiện']) {
      expect(find.text(category), findsOneWidget);
    }
    expect(inItem('AIR_CON', 'Dùng chung'), findsOneWidget);
    expect(inItem('BED', 'Cá nhân'), findsOneWidget);

    await fill(tester);
    expect(shots, ['AIR_CON', null, null]);
    expect(find.text('Ảnh toàn cảnh phòng (2/2)'), findsOneWidget);
    expect(find.text('Chưa nộp được'), findsNothing);
    expect(enabled(tester, 'Nộp biên bản'), isTrue);
  });

  testWidgets('món sổ đang ghi hỏng thì báo cho sinh viên biết', (tester) async {
    final items = server.data['/me/inspection-items']['items'] as List;
    (items.firstWhere((i) => i['code'] == 'BED') as Map)['condition'] = 'DAMAGED';
    await open(tester);
    expect(find.textContaining('Sổ tài sản đang ghi'), findsOneWidget);
    expect(inItem('BED', 'Sổ tài sản đang ghi: Hỏng'), findsOneWidget);
  });

  testWidgets('"Tất cả Tốt" chỉ điền mục chưa chọn trong nhóm đó', (tester) async {
    await open(tester);
    await tapIn(tester, 'DESK', 'Hỏng');
    await tapText(tester, 'Tất cả Tốt'); // the last group
    expect(find.textContaining('Còn 12 mục'), findsOneWidget);
    await allGood(tester);
    expect(find.textContaining('chưa chọn tình trạng'), findsNothing);
    expect(find.textContaining('Bàn học: cần ghi chú\nBàn học: cần ảnh'), findsOneWidget);
  });

  testWidgets('mục hỏng cần ghi chú và ảnh; bỏ chụp thì không thêm ảnh; bỏ ảnh được', (tester) async {
    camera = [null, 'p1'];
    await open(tester);
    await tapIn(tester, 'DESK', 'Mất');
    await tester.enterText(find.byType(TextFormField), '   ');
    await tester.pumpAndSettle();
    expect(find.textContaining('Bàn học: cần ghi chú'), findsOneWidget);
    await tester.enterText(find.byType(TextFormField), 'Không thấy');
    await tester.pumpAndSettle();
    expect(find.textContaining('Bàn học: cần ghi chú'), findsNothing);
    await tapIn(tester, 'DESK', 'Chụp ảnh');
    expect(find.textContaining('Bàn học: cần ảnh'), findsOneWidget);
    await tapIn(tester, 'DESK', 'Chụp ảnh');
    expect(find.textContaining('Bàn học: cần ảnh'), findsNothing);
    await tester.tap(find.byTooltip('Bỏ ảnh'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Bàn học: cần ảnh'), findsOneWidget);
    // fine after all: no note or photo asked
    await tapIn(tester, 'DESK', 'Tốt');
    expect(find.byType(TextFormField), findsNothing);
    expect(find.textContaining('Bàn học'), findsOneWidget); // its name only
  });

  testWidgets('nộp: hỏi lại, gửi đúng JSON, xóa nháp, chuyển sang xem', (tester) async {
    await open(tester);
    await fill(tester);
    server.onWrite = (_) {
      server.data['/me/bookings/16/inspections'] = [record()];
      server.data['/me/stays'] = [stay()];
      return jsonResponse(record(), 201);
    };
    await tapText(tester, 'Nộp biên bản');
    expect(find.text('Nộp rồi không sửa được. Nộp biên bản?'), findsOneWidget);
    await tapText(tester, 'Không');
    expect(server.writes, isEmpty);
    await tapText(tester, 'Nộp biên bản');
    await tapText(tester, 'Nộp');
    final sent = server.writes.single;
    expect(FakeServer.path(sent), '/me/bookings/16/inspections');
    final body = jsonDecode(utf8.decode(sent.bodyBytes));
    expect(body['kind'], 'CHECK_IN');
    expect(body['overviewPhotoIds'], ['p2', 'p3']);
    expect(body['items'], hasLength(17));
    expect((body['items'] as List).singleWhere((i) => i['condition'] != 'OK'), {
      'code': 'AIR_CON',
      'condition': 'DAMAGED',
      'note': 'Không mát',
      'photoIds': ['p1'],
    });
    expect(storage.values.keys, ['token']);
    expect(find.text('Đã nộp biên bản'), findsOneWidget);
    expect(find.text('Nộp biên bản'), findsNothing);
    expect(find.text('Rèm: Hỏng'), findsOneWidget);
    expect(find.text('Rèm rách một góc'), findsOneWidget);
  });

  testWidgets('đóng app rồi mở lại còn nguyên nháp', (tester) async {
    await open(tester);
    await fill(tester);
    camera = ['p4'];
    await open(tester);
    expect(find.text('Không mát'), findsOneWidget);
    expect(find.text('Ảnh toàn cảnh phòng (2/2)'), findsOneWidget);
    expect(enabled(tester, 'Nộp biên bản'), isTrue);
  });

  testWidgets('biên bản tự chốt giữa lúc làm: hiện câu của máy chủ, chuyển sang xem', (tester) async {
    await open(tester);
    await fill(tester);
    const message = 'Biên bản này đã được nộp, không sửa được';
    server.onWrite = (_) {
      server.data['/me/bookings/16/inspections'] = [record(auto: true)];
      return jsonResponse({'code': 'RECORD_ALREADY_SUBMITTED', 'message': message}, 409);
    };
    await tapText(tester, 'Nộp biên bản');
    await tapText(tester, 'Nộp');
    expect(find.text(message), findsOneWidget);
    expect(find.text('Tự chốt'), findsOneWidget);
    expect(find.textContaining('17 mục tốt'), findsOneWidget);
    expect(storage.values.keys, ['token']);
  });

  testWidgets('biên bản tự chốt thì chụp ảnh về là chuyển sang xem', (tester) async {
    camera = [];
    await open(tester);
    server.data['/me/bookings/16/inspections'] = [record(auto: true)];
    await overview(tester, 1);
    expect(find.text('Tự chốt'), findsOneWidget);
  });

  testWidgets('mất mạng lúc nộp: không gửi lại; tải lại được mới bấm tiếp, nháp còn nguyên', (tester) async {
    await open(tester);
    await fill(tester);
    server.down = true;
    await tapText(tester, 'Nộp biên bản');
    await tapText(tester, 'Nộp');
    expect(server.writes, hasLength(1));
    expect(find.text('Nộp biên bản'), findsNothing);
    server.down = false;
    await tapText(tester, 'Thử lại');
    expect(find.text('Không mát'), findsOneWidget);
    expect(enabled(tester, 'Nộp biên bản'), isTrue);
    expect(server.writes, hasLength(1));
  });

  testWidgets('danh mục đổi giữa lúc làm: sau khi bị từ chối thì hiện mục mới', (tester) async {
    await open(tester);
    await fill(tester);
    server.onWrite = (_) {
      final items = server.data['/me/inspection-items']['items'] as List;
      items.removeWhere((i) => i['code'] == 'BED');
      items.add({'code': 'FAN', 'name': 'Quạt', 'category': 'Thiết bị', 'scope': 'SHARED', 'damagePrice': 1});
      return jsonResponse({'code': 'UNKNOWN_ITEM', 'message': 'Mục BED không có'}, 422);
    };
    await tapText(tester, 'Nộp biên bản');
    await tapText(tester, 'Nộp');
    expect(find.textContaining('Còn 1 mục chưa chọn tình trạng: Quạt'), findsOneWidget);
    expect(find.byKey(const ValueKey('item-BED')), findsNothing);
    expect(find.text('Không mát'), findsOneWidget);
  });

  testWidgets('xem biên bản đã nộp: giờ nộp, mục hỏng, ảnh; phóng to ảnh', (tester) async {
    server.data['/me/stays'] = [stay()];
    server.data['/me/bookings/16/inspections'] = [record()];
    await openApp(tester, server, tab: 'Phòng');
    expect(find.text('Lập biên bản nhận phòng'), findsNothing);
    await tapText(tester, 'Xem biên bản');
    expect(find.text('Biên bản nhận phòng'), findsOneWidget);
    expect(find.text('Nộp lúc 02/01/2027 08:00'), findsOneWidget);
    expect(find.text('Tự chốt'), findsNothing);
    expect(find.textContaining('16 mục tốt: Giường, Bàn học'), findsOneWidget);
    expect(find.byType(Image), findsNWidgets(3));
    await tester.tap(find.byType(Image).first);
    await tester.pumpAndSettle();
    expect(find.byType(InteractiveViewer), findsOneWidget);
  });

  testWidgets('các lần ở trước bấm vào xem được; ảnh tải lỗi thì bấm tải lại', (tester) async {
    final id = fixture('records_check_in')[0]['itemPhotos']['CURTAIN'][0];
    server.data['/files/$id'] = null;
    server.data['/me/stays'] = [
      stay({'status': 'CHECKED_OUT', 'checkOutDate': '2026-12-11'}),
    ];
    server.data['/me/bookings/16/inspections'] = [record()];
    // an old check-out has no statement
    const none = {'code': 'INVALID_STATE', 'message': 'Nhân viên chưa kiểm tra phòng, chưa có bảng kê'};
    server.data['/me/bookings/16/settlement'] = jsonResponse(none, 409);
    server.data['/me/bookings/16/refund-progress'] = fixture('progress_left');
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'DOM_A-101 / B2');
    expect(find.text('Số thực nhận'), findsNothing);
    await tapText(tester, 'Xem biên bản');
    expect(find.byType(Image), findsNWidgets(2));
    server.data['/files/$id'] = http.Response.bytes(photo, 200);
    await tester.tap(find.byTooltip('Tải lại ảnh'));
    await tester.pumpAndSettle();
    expect(find.byType(Image), findsNWidgets(3));
  });

  testWidgets('chưa có biên bản nào', (tester) async {
    server.data['/me/stays'] = [stay()];
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Xem biên bản');
    expect(find.text('Chưa có biên bản nào'), findsOneWidget);
  });

  testWidgets('rộng 360, cỡ chữ 1,3 không tràn', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await open(tester, size: const Size(360, 640));
    await fill(tester);
    server.onWrite = (_) {
      server.data['/me/bookings/16/inspections'] = [record()];
      return jsonResponse(record(), 201);
    };
    await tapText(tester, 'Nộp biên bản');
    await tapText(tester, 'Nộp');
    expect(find.text('Rèm: Hỏng'), findsOneWidget);
  });

  testWidgets('nháp của đơn khác không lẫn vào', (tester) async {
    await DraftBox(storage).write(RecordDraft(99, 'CHECK_IN')..overview.addAll(['x', 'y']));
    await open(tester);
    expect(find.text('Ảnh toàn cảnh phòng (0/2)'), findsOneWidget);
  });
}
