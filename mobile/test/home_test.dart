import 'dart:async';

import 'package:app/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  int selectedTab(WidgetTester tester) => tester.widget<NavigationBar>(find.byType(NavigationBar)).selectedIndex;

  testWidgets('lời chào, MSSV, bốn tab', (tester) async {
    await openApp(tester, server);
    expect(find.text('Xin chào, Trần Minh An'), findsOneWidget);
    expect(find.text('MSSV AI180001'), findsOneWidget);
    for (final tab in ['Trang chủ', 'Đăng ký', 'Phòng', 'Hóa đơn']) {
      expect(find.descendant(of: find.byType(NavigationBar), matching: find.text(tab)), findsOneWidget);
    }
  });

  testWidgets('"Việc tiếp theo" dẫn tới đúng tab', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    await openApp(tester, server);
    expect(find.text('Thanh toán trước 07/11/2026 08:00'), findsOneWidget);
    await tapText(tester, 'Mở');
    expect(selectedTab(tester), 1);
  });

  testWidgets('"Việc tiếp theo" hóa đơn và phòng', (tester) async {
    server.data['/me/registration'] = fixture('registration_after_allocation');
    server.data['/me/invoices'] = fixture('invoices_utility');
    server.data['/me/room'] = fixture('room_assigned');
    await openApp(tester, server);
    await tapText(tester, 'Mở');
    expect(selectedTab(tester), 3);
    server.data['/me/invoices'] = [];
    await openTab(tester, 'Trang chủ');
    await tester.drag(find.text('Xin chào, Trần Minh An'), const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(find.text('Phòng của bạn: Tòa A, phòng 303, giường B4'), findsOneWidget);
    await tapText(tester, 'Mở');
    expect(selectedTab(tester), 2);
  });

  testWidgets('không có việc thì không có nút', (tester) async {
    server.data['/me/registration'] = fixture('registration_renewal_not_for_me');
    await openApp(tester, server);
    expect(find.text('Hiện không có việc cần làm'), findsOneWidget);
    expect(find.text('Mở'), findsNothing);
  });

  testWidgets('dòng giờ demo chỉ hiện ở profile demo', (tester) async {
    await openApp(tester, server);
    expect(find.textContaining('Giờ demo: '), findsOneWidget);
    server.data['/clock']['demo'] = false;
    await tester.drag(find.text('Xin chào, Trần Minh An'), const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(find.textContaining('Giờ demo'), findsNothing);
  });

  testWidgets('mất mạng thì có nút Thử lại', (tester) async {
    server.down = true;
    await openApp(tester, server);
    expect(find.text('Không kết nối được máy chủ'), findsOneWidget);
    server.down = false;
    await tapText(tester, 'Thử lại');
    expect(find.text('Không kết nối được máy chủ'), findsNothing);
    expect(find.text('Xin chào, Trần Minh An'), findsOneWidget);
  });

  testWidgets('chỉ một phần lỗi: nói rõ phần nào, phần khác vẫn hiện', (tester) async {
    server.data['/me/invoices'] = null;
    server.data['/me/room'] = null;
    await openApp(tester, server);
    expect(find.text('Không tải được hóa đơn, phòng.'), findsOneWidget);
    expect(find.text('Máy chủ đang bận, hãy thử lại'), findsOneWidget);
    expect(find.text('Không tải được việc tiếp theo.'), findsOneWidget);
    expect(find.text('90 / 100'), findsOneWidget);
    await openTab(tester, 'Hóa đơn');
    expect(find.text('Bạn chưa có hóa đơn nào.'), findsNothing);
  });

  testWidgets('tải lại lỗi thì dữ liệu cũ vẫn còn', (tester) async {
    await openApp(tester, server);
    server.down = true;
    await tester.drag(find.text('Xin chào, Trần Minh An'), const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(find.text('Không tải được dữ liệu.'), findsOneWidget);
    expect(find.text('90 / 100'), findsOneWidget);
  });

  testWidgets('đang tải: khung xám, không vòng xoay', (tester) async {
    final slow = Completer<dynamic>();
    server.data['/me/profile'] = slow.future;
    await openApp(tester, server);
    expect(find.byType(Skeleton), findsOneWidget);
    expect(find.bySemanticsLabel('Đang tải'), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsNothing);
    slow.complete(fixture('profile'));
    await tester.pumpAndSettle();
    expect(find.byType(Skeleton), findsNothing);
  });

  testWidgets('đang tải dở mà đổi tab thì không báo lỗi', (tester) async {
    final slow = Completer<dynamic>();
    server.data['/me/registration'] = fixture('registration_pending_group');
    server.data['/me/invoices'] = slow.future;
    await openApp(tester, server);
    for (final tab in ['Đăng ký', 'Phòng', 'Trang chủ']) {
      await openTab(tester, tab);
      expect(find.textContaining('Không tải được'), findsNothing, reason: tab);
    }
    slow.complete([]);
    await tester.pumpAndSettle();
    expect(find.text('Thanh toán trước 07/11/2026 08:00'), findsOneWidget);
  });

  testWidgets('hồ sơ', (tester) async {
    await openApp(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Hồ sơ');
    for (final text in ['AI180001', 'Trần Minh An', 'sv001@demo.campusstay.local', 'Nam', 'K18', 'AI', 'Đang học']) {
      expect(find.text(text), findsOneWidget);
    }
    expect(find.text('Thông tin sai? Hãy liên hệ Ban quản lý KTX để được sửa.'), findsOneWidget);
  });

  testWidgets('đăng xuất về màn đăng nhập, không kèm thông báo', (tester) async {
    await openApp(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Đăng xuất');
    expect(find.text('Gửi mã'), findsOneWidget);
    expect(find.text('Phiên đăng nhập đã hết'), findsNothing);
  });

  testWidgets('hết phiên khi đang mở màn con thì về thẳng đăng nhập', (tester) async {
    await openApp(tester, server);
    await tapText(tester, 'Xem / sửa khảo sát');
    server.onWrite = (_) => http.Response('', 401);
    await tapText(tester, 'Lưu câu trả lời');
    expect(find.text('Phiên đăng nhập đã hết'), findsOneWidget);
    expect(find.text('Gửi mã'), findsOneWidget);
  });
}
