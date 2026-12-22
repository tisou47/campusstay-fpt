import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  // 09:00–11:00 and 14:00–16:00 in Vietnam.
  Map<String, Object?> day([Map<String, Object?> changes = const {}]) => {
    'id': 4,
    'title': 'Ngày gia đình tháng 1',
    'area': 'Sảnh tầng 1 tòa A',
    'note': 'Mang theo giấy tờ tùy thân',
    'heldOn': '2027-01-10',
    'buildingCodes': ['DOM_A', 'DOM_B'],
    'registrationClosesAt': '2027-01-08T10:00:00Z',
    'maxGuests': 3,
    'cancelReason': null,
    'canRegister': true,
    'slots': [
      {'id': 11, 'startsAt': '2027-01-10T02:00:00Z', 'endsAt': '2027-01-10T04:00:00Z', 'remaining': 0},
      {'id': 12, 'startsAt': '2027-01-10T07:00:00Z', 'endsAt': '2027-01-10T09:00:00Z', 'remaining': 20},
    ],
    'registration': null,
    ...changes,
  };
  Map<String, Object?> registered([Map<String, Object?> changes = const {}]) => day({
    'canRegister': false,
    'registration': {
      'slotId': 12,
      'startsAt': '2027-01-10T07:00:00Z',
      'endsAt': '2027-01-10T09:00:00Z',
      'canCancel': true,
      'guests': [
        {'id': 1, 'fullName': 'Trần Thị Hoa', 'relationship': 'Mẹ', 'birthYear': 1975, 'status': 'NOT_ARRIVED'},
        {'id': 2, 'fullName': null, 'relationship': null, 'birthYear': null, 'status': 'LEFT'},
      ],
    },
    ...changes,
  });

  Future<void> field(WidgetTester tester, String key, String text) async {
    await tester.ensureVisible(find.byKey(ValueKey(key)));
    await tester.enterText(find.byKey(ValueKey(key)), text);
    await tester.pump();
  }

  testWidgets('máy chủ cũ trả 404 hoặc không có ngày nào: không có thẻ, không báo lỗi', (tester) async {
    await openApp(tester, server, tab: 'Phòng');
    expect(find.textContaining('Ngày gia đình'), findsNothing);
    expect(find.textContaining('Không tải được'), findsNothing);
    server.data['/me/family-days'] = [];
    await tester.pumpWidget(const SizedBox());
    await openApp(tester, server, tab: 'Phòng');
    expect(find.textContaining('Ngày gia đình'), findsNothing);
  });

  testWidgets('ngày mở đăng ký: thông tin, hạn theo giờ Việt Nam; đăng ký đủ người rồi gửi', (tester) async {
    server.data['/me/family-days'] = [day()];
    await openApp(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.text('Ngày gia đình tháng 1 · 10/01/2027'), 200);
    expect(find.text('Nơi tiếp: Sảnh tầng 1 tòa A · Tòa DOM_A, DOM_B'), findsOneWidget);
    expect(find.text('Mang theo giấy tờ tùy thân'), findsOneWidget);
    expect(find.text('Hạn đăng ký: 08/01/2027 17:00'), findsOneWidget);

    await tapText(tester, 'Đăng ký người thân');
    expect(find.text('Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).'), findsOneWidget);
    expect(find.text('09:00–11:00 · hết chỗ'), findsOneWidget);
    expect(enabled(tester, 'Đăng ký'), isFalse);
    await tapText(tester, '14:00–16:00 · còn 20 chỗ');
    await field(tester, 'guest-0-name', '  Trần Thị Hoa ');
    await field(tester, 'guest-0-relationship', 'Mẹ');
    await field(tester, 'guest-0-year', '1975');
    await tapText(tester, 'Thêm người thân');
    await field(tester, 'guest-1-name', 'Trần Văn Bé');
    await field(tester, 'guest-1-relationship', 'Em');
    await field(tester, 'guest-1-year', '2015');
    server.data['/me/family-days'] = [registered()];
    await tapText(tester, 'Đăng ký');
    final write = server.writes.single;
    expect(write.method, 'POST');
    expect(write.url.path, endsWith('/me/family-days/4/registration'));
    expect(jsonDecode(write.body), {
      'slotId': 12,
      'guests': [
        {'fullName': 'Trần Thị Hoa', 'relationship': 'Mẹ', 'birthYear': 1975},
        {'fullName': 'Trần Văn Bé', 'relationship': 'Em', 'birthYear': 2015},
      ],
    });
    expect(find.text('Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).'), findsNothing);
  });

  testWidgets('chưa đủ thông tin thì nút Đăng ký khóa; không thêm quá số người tối đa', (tester) async {
    server.data['/me/family-days'] = [
      day({'maxGuests': 1}),
    ];
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Đăng ký người thân');
    await tapText(tester, '14:00–16:00 · còn 20 chỗ');
    await field(tester, 'guest-0-name', 'A');
    await field(tester, 'guest-0-relationship', 'Mẹ');
    await field(tester, 'guest-0-year', '1975');
    expect(enabled(tester, 'Đăng ký'), isFalse); // a one-letter name
    await field(tester, 'guest-0-name', 'An');
    expect(enabled(tester, 'Đăng ký'), isTrue);
    expect(enabled(tester, 'Thêm người thân'), isFalse);
    expect(find.text('Tối đa 1 người, ít nhất một người từ 18 tuổi.'), findsOneWidget);
  });

  testWidgets('máy chủ từ chối thì hiện câu của máy chủ và giữ màn đăng ký', (tester) async {
    server.data['/me/family-days'] = [day()];
    server.onWrite = (_) =>
        jsonResponse({'code': 'ADULT_REQUIRED', 'message': 'Cần ít nhất một người từ 18 tuổi.'}, 422);
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Đăng ký người thân');
    await tapText(tester, '14:00–16:00 · còn 20 chỗ');
    await field(tester, 'guest-0-name', 'Trần Văn Bé');
    await field(tester, 'guest-0-relationship', 'Em');
    await field(tester, 'guest-0-year', '2015');
    await tapText(tester, 'Đăng ký');
    expect(find.text('Cần ít nhất một người từ 18 tuổi.'), findsOneWidget);
    expect(find.text('Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).'), findsOneWidget);
  });

  testWidgets('khung vừa đầy lúc gửi: màn đăng ký hiện số chỗ mới', (tester) async {
    server.data['/me/family-days'] = [day()];
    server.onWrite = (_) => jsonResponse({'code': 'SLOT_FULL', 'message': 'Khung giờ này đã hết chỗ.'}, 409);
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Đăng ký người thân');
    await tapText(tester, '14:00–16:00 · còn 20 chỗ');
    await field(tester, 'guest-0-name', 'Trần Thị Hoa');
    await field(tester, 'guest-0-relationship', 'Mẹ');
    await field(tester, 'guest-0-year', '1975');
    final full = day({'canRegister': false});
    (full['slots']! as List)[1]['remaining'] = 0;
    server.data['/me/family-days'] = [full];
    await tapText(tester, 'Đăng ký');
    expect(find.text('Khung giờ này đã hết chỗ.'), findsOneWidget);
    expect(find.text('14:00–16:00 · hết chỗ'), findsOneWidget);
  });

  testWidgets('đã đăng ký: khung giờ, từng người với trạng thái, tên đã xóa; hủy phải hỏi lại', (tester) async {
    server.data['/me/family-days'] = [registered()];
    await openApp(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.text('Khung giờ của bạn: 14:00–16:00'), 200);
    expect(find.text('Trần Thị Hoa'), findsOneWidget);
    expect(find.text('Mẹ · 1975'), findsOneWidget);
    expect(find.text('Chưa tới'), findsOneWidget);
    expect(find.text('Đã xóa tên'), findsOneWidget);
    expect(find.text('Đã ra'), findsOneWidget);
    expect(find.text('Đăng ký người thân'), findsNothing);
    await tapText(tester, 'Hủy đăng ký');
    expect(server.writes, isEmpty);
    await tapText(tester, 'Hủy đăng ký'); // the dialog's button
    expect(server.writes.single.method, 'DELETE');
    expect(server.writes.single.url.path, endsWith('/me/family-days/4/registration'));
  });

  testWidgets('không hủy được nữa thì không có nút; ngày bị hủy hiện lý do', (tester) async {
    final r = registered();
    server.data['/me/family-days'] = [
      {
        ...r,
        'cancelReason': 'Mưa bão, dời sang tháng sau',
        'registration': {...r['registration'] as Map, 'canCancel': false},
      },
    ];
    await openApp(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.text('Ngày gia đình đã bị hủy'), 200);
    expect(find.text('Lý do: Mưa bão, dời sang tháng sau'), findsOneWidget);
    expect(find.text('Hủy đăng ký'), findsNothing);
  });

  testWidgets('không đăng ký được thì nói vì sao: hết hạn, hoặc mọi khung đã hết chỗ', (tester) async {
    // The test clock is 06/11/2026.
    server.data['/me/family-days'] = [
      day({'canRegister': false, 'registrationClosesAt': '2026-11-01T00:00:00Z'}),
    ];
    await openApp(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.text('Đã hết hạn đăng ký'), 200);
    expect(find.text('Đăng ký người thân'), findsNothing);

    await tester.pumpWidget(const SizedBox());
    final full = day({'canRegister': false});
    server.data['/me/family-days'] = [
      {
        ...full,
        'slots': [
          for (final s in full['slots'] as List) {...s as Map, 'remaining': 0},
        ],
      },
    ];
    await openApp(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.text('Các khung giờ đã hết chỗ'), 200);
    expect(find.text('Đã hết hạn đăng ký'), findsNothing);
  });
}
