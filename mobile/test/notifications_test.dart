import 'package:flutter_test/flutter_test.dart';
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
}
