import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Map<String, Object?> privacy([Map<String, Object?> changes = const {}]) => {
    'noticeVersion': '2026-12',
    'readVersion': null,
    'readAt': null,
    'erasure': null,
    'blockers': <String>[],
    ...changes,
  };

  Future<void> openProfile(WidgetTester tester) async {
    await openApp(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Hồ sơ');
  }

  testWidgets('máy chủ cũ trả 404: không có thẻ, không báo lỗi tải dữ liệu', (tester) async {
    await openProfile(tester);
    expect(find.text('MSSV'), findsOneWidget);
    expect(find.text('Thông báo về dữ liệu cá nhân'), findsNothing);
    expect(find.textContaining('Không tải được'), findsNothing);
  });

  testWidgets('chưa đọc: đủ sáu đoạn, bấm Tôi đã đọc thì gửi đúng phiên bản; tải dữ liệu chỉ có trên web', (
    tester,
  ) async {
    server.data['/me/privacy'] = privacy();
    await openProfile(tester);
    expect(find.text('Thông báo về dữ liệu cá nhân'), findsOneWidget);
    for (final head in [
      'KTX giữ gì:',
      'Để làm gì:',
      'Ai xem được:',
      'Giữ bao lâu:',
      'Phần không xóa được:',
      'Quyền của bạn:',
    ]) {
      expect(find.textContaining(head, findRichText: true), findsOneWidget);
    }
    expect(
      find.textContaining(
        'kiểm tra và sửa chữa; họ tên, quan hệ và năm sinh của người thân bạn đăng ký ngày gia đình (tự xóa, mặc định sau 90 ngày).',
        findRichText: true,
      ),
      findsOneWidget,
    );
    expect(find.text('Tải dữ liệu của bạn trên web.'), findsOneWidget);
    server.data['/me/privacy'] = privacy({'readVersion': '2026-12', 'readAt': '2026-12-20T03:00:00Z'});
    await tapText(tester, 'Tôi đã đọc');
    expect(server.writes.single.url.path, endsWith('/me/privacy/notice'));
    expect(jsonDecode(server.writes.single.body), {'version': '2026-12'});
    expect(find.text('Tôi đã đọc'), findsNothing);
    expect(find.text('Bạn đã đọc thông báo này lúc 20/12/2026 10:00.'), findsOneWidget);
  });

  testWidgets('xin xóa: hỏi lại đúng hậu quả rồi gửi lý do đã cắt khoảng trắng', (tester) async {
    server.data['/me/privacy'] = privacy();
    await openProfile(tester);
    await tapText(tester, 'Yêu cầu xóa dữ liệu');
    expect(find.textContaining('Bạn không đăng nhập được nữa và không khôi phục được.'), findsOneWidget);
    expect(find.textContaining('Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV.'), findsOneWidget);
    await tester.enterText(find.byKey(const ValueKey('erasure-reason')), '  Em đã ra trường  ');
    await tapText(tester, 'Gửi yêu cầu');
    expect(jsonDecode(server.writes.single.body), {'reason': 'Em đã ra trường'});
  });

  testWidgets('xin xóa không ghi lý do thì gửi null; Thôi thì không gửi', (tester) async {
    server.data['/me/privacy'] = privacy();
    await openProfile(tester);
    await tapText(tester, 'Yêu cầu xóa dữ liệu');
    await tapText(tester, 'Thôi');
    expect(server.writes, isEmpty);
    await tapText(tester, 'Yêu cầu xóa dữ liệu');
    await tapText(tester, 'Gửi yêu cầu');
    expect(jsonDecode(server.writes.single.body), {'reason': null});
  });

  testWidgets('còn ràng buộc thì khóa nút và ghi lý do', (tester) async {
    server.data['/me/privacy'] = privacy({
      'blockers': ['Bạn còn giữ giường ở KTX', 'Còn hóa đơn chưa trả'],
    });
    await openProfile(tester);
    expect(find.text('• Bạn còn giữ giường ở KTX'), findsOneWidget);
    expect(find.text('• Còn hóa đơn chưa trả'), findsOneWidget);
    expect(tester.widget<OutlinedButton>(find.widgetWithText(OutlinedButton, 'Yêu cầu xóa dữ liệu')).onPressed, isNull);
  });

  testWidgets('đang chờ thì báo, không gửi thêm; bị từ chối thì hiện lý do và gửi lại được', (tester) async {
    final erasure = {
      'id': 3,
      'status': 'PENDING',
      'reason': null,
      'requestedAt': '2026-12-20T03:00:00Z',
      'decidedAt': null,
      'note': null,
    };
    server.data['/me/privacy'] = privacy({'erasure': erasure});
    await openProfile(tester);
    expect(find.text('Đang chờ quản lý KTX duyệt yêu cầu xóa dữ liệu'), findsOneWidget);
    expect(find.text('Yêu cầu xóa dữ liệu'), findsNothing);

    await tester.pumpWidget(const SizedBox());
    server.data['/me/privacy'] = privacy({
      'erasure': {
        ...erasure,
        'status': 'REJECTED',
        'decidedAt': '2026-12-21T03:00:00Z',
        'note': 'Còn khiếu nại đang mở',
      },
    });
    await openProfile(tester);
    expect(find.text('Yêu cầu xóa dữ liệu bị từ chối'), findsOneWidget);
    expect(find.text('Lý do: Còn khiếu nại đang mở'), findsOneWidget);
    expect(
      tester.widget<OutlinedButton>(find.widgetWithText(OutlinedButton, 'Yêu cầu xóa dữ liệu')).onPressed,
      isNotNull,
    );
  });
}
