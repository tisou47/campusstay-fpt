import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;

  Map<String, dynamic> item(int id, {bool read = false}) => {
    ...fixture('notifications')[0],
    'id': id,
    'title': 'Tin $id',
    'read': read,
  };

  setUp(() => server = FakeServer()..data['/me/notifications'] = [item(3), item(2, read: true), item(1)]);

  Future<void> openList(WidgetTester tester) async {
    await tester.tap(find.byTooltip('Thông báo'));
    await tester.pumpAndSettle();
  }

  testWidgets('chuông ghi số chưa đọc; danh sách giữ thứ tự của máy chủ', (tester) async {
    await openApp(tester, server);
    expect(find.descendant(of: find.byType(Badge), matching: find.text('2')), findsOneWidget);
    await openList(tester);
    expect(
      [
        for (final id in [3, 2, 1]) tester.getTopLeft(find.text('Tin $id')).dy,
      ],
      orderedEquals(
        [
          for (final id in [3, 2, 1]) tester.getTopLeft(find.text('Tin $id')).dy,
        ]..sort(),
      ),
    );
    expect(find.textContaining('vừa được nhân viên đổi'), findsNWidgets(3));
    expect(find.text('02/01/2027 08:00'), findsNWidgets(3));
  });

  testWidgets('bấm vào là đã đọc; tin đã đọc thì không gửi nữa', (tester) async {
    server.onWrite = (r) {
      server.data['/me/notifications'] = [item(3, read: true), item(2, read: true), item(1)];
      return jsonResponse(null, 200);
    };
    await openApp(tester, server);
    await openList(tester);
    expect(find.text('Chưa đọc'), findsNWidgets(2));
    await tapText(tester, 'Tin 3');
    expect(FakeServer.path(server.writes.single), '/me/notifications/3/read');
    expect(find.text('Chưa đọc'), findsOneWidget);
    await tapText(tester, 'Tin 2');
    expect(server.writes, hasLength(1));
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.descendant(of: find.byType(Badge), matching: find.text('1')), findsOneWidget);
  });

  testWidgets('đánh dấu lỗi thì báo, thông báo còn nguyên', (tester) async {
    await openApp(tester, server);
    await openList(tester);
    server.down = true;
    await tapText(tester, 'Tin 3');
    expect(find.text('Không kết nối được máy chủ'), findsWidgets);
    expect(find.text('Tin 3'), findsOneWidget);
    expect(find.text('Chưa đọc'), findsNWidgets(2));
  });

  testWidgets('không có tin chưa đọc thì chuông không có số; danh sách rỗng', (tester) async {
    server.data['/me/notifications'] = [];
    await openApp(tester, server);
    expect(tester.widget<Badge>(find.byType(Badge)).isLabelVisible, isFalse);
    await openList(tester);
    expect(find.text('Chưa có thông báo nào'), findsOneWidget);
  });

  Map<String, dynamic> post(int id, {bool read = false, bool pinned = false, String? title}) => {
    'id': id,
    'category': 'OPERATIONS',
    'title': title ?? 'Bài $id',
    'body': 'Nội dung $id\nDòng hai',
    'pinned': pinned,
    'read': read,
    'createdAt': '2026-11-02T14:15:00Z',
  };

  testWidgets('chuông cộng cả tin; Bảng tin đứng trên, tin ghim có nhãn, chưa hiện nội dung', (tester) async {
    server.data['/me/announcements'] = [post(5, pinned: true), post(4, read: true)];
    await openApp(tester, server);
    expect(find.descendant(of: find.byType(Badge), matching: find.text('3')), findsOneWidget);
    await openList(tester);
    expect(tester.getTopLeft(find.text('Bảng tin')).dy, lessThan(tester.getTopLeft(find.text('Bài 5')).dy));
    expect(tester.getTopLeft(find.text('Bài 4')).dy, lessThan(tester.getTopLeft(find.text('Thông báo của bạn')).dy));
    expect(find.text('Ghim'), findsOneWidget);
    expect(find.textContaining('Vận hành'), findsNWidgets(2));
    expect(find.textContaining('Nội dung'), findsNothing);
  });

  testWidgets('mở tin thì hiện nội dung và tính đã đọc một lần', (tester) async {
    server.data['/me/notifications'] = [];
    server.data['/me/announcements'] = [post(5)];
    server.onWrite = (r) {
      server.data['/me/announcements'] = [post(5, read: true)];
      return http.Response('', 204);
    };
    await openApp(tester, server);
    await openList(tester);
    await tapText(tester, 'Bài 5');
    expect(find.text('Nội dung 5\nDòng hai'), findsOneWidget);
    expect(find.text('Chưa đọc'), findsNothing);
    await tapText(tester, 'Bài 5');
    expect(find.textContaining('Nội dung'), findsNothing);
    await tapText(tester, 'Bài 5');
    expect(FakeServer.path(server.writes.single), '/me/announcements/5/read');
  });

  testWidgets('tin vừa bị gỡ: báo lỗi, tin biến khỏi danh sách', (tester) async {
    server.data['/me/announcements'] = [post(5)];
    server.onWrite = (r) {
      server.data['/me/announcements'] = [];
      return jsonResponse({'code': 'NOT_FOUND', 'message': 'Không tìm thấy dữ liệu'}, 404);
    };
    await openApp(tester, server);
    await openList(tester);
    await tapText(tester, 'Bài 5');
    expect(find.text('Không tìm thấy dữ liệu'), findsOneWidget);
    expect(find.text('Bài 5'), findsNothing);
    expect(find.text('Chưa có tin nào'), findsOneWidget);
  });

  testWidgets('không tải được bảng tin thì thông báo cá nhân vẫn hiện', (tester) async {
    server.data['/me/announcements'] = null;
    await openApp(tester, server);
    await openList(tester);
    expect(find.text('Không tải được bảng tin.'), findsOneWidget);
    expect(find.text('Tin 3'), findsOneWidget);
    expect(find.text('Chưa có tin nào'), findsNothing);
  });

  testWidgets('màn 320 px, chữ to, tiêu đề dài liền không tràn', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    final long = 'x' * 200;
    server.data['/me/announcements'] = [post(5, pinned: true, title: long)];
    await openApp(tester, server, size: const Size(320, 640));
    await openList(tester);
    await tapText(tester, long);
    expect(find.textContaining('Nội dung 5'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
