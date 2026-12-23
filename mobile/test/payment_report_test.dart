import 'dart:convert';

import 'package:app/screens/invoice_detail.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() {
    server = FakeServer();
    qrClient = MockClient((_) async => http.Response('', 500));
  });

  Map<String, Object?> report(String status, [Map<String, Object?> changes = const {}]) => {
    'status': status,
    'amount': 2500000,
    'transferredOn': '2026-11-02',
    'reference': 'FT123',
    'rejectReason': null,
    'createdAt': '2026-11-02T03:00:00Z',
    'decidedAt': null,
    ...changes,
  };

  /// The unpaid registration invoice (due 04/11/2026 08:00, server day 06/11/2026) with [changes].
  Future<void> open(WidgetTester tester, [Map<String, Object?> changes = const {}]) async {
    server.data['/me/invoices'] = [
      {...fixture('invoices_unpaid')[0], ...changes},
    ];
    await openApp(tester, server, tab: 'Hóa đơn');
    await tapText(tester, 'CS00000045');
  }

  testWidgets('máy chủ cũ không gửi canReport, report: không hiện gì mới', (tester) async {
    await open(tester);
    expect(find.text('Tôi đã chuyển khoản'), findsNothing);
    expect(find.textContaining('quản lý KTX'), findsNothing);
  });

  testWidgets('báo đã chuyển: số tiền điền sẵn, ngày mặc định hôm nay theo giờ máy chủ, không chọn được ngày sau', (
    tester,
  ) async {
    await open(tester, {'canReport': true, 'report': null});
    await tapText(tester, 'Tôi đã chuyển khoản');
    expect(
      find.text('Báo cáo này không thay cho việc chuyển tiền. Quản lý KTX sẽ kiểm tra với ngân hàng.'),
      findsOneWidget,
    );
    expect(tester.widget<TextField>(find.byKey(const ValueKey('amount'))).controller!.text, '2500000');
    expect(find.text('Ngày chuyển: 06/11/2026'), findsOneWidget);

    await tapText(tester, 'Chọn ngày chuyển');
    expect(tester.widget<DatePickerDialog>(find.byType(DatePickerDialog)).lastDate, DateTime(2026, 11, 6));
    await tester.tap(find.text('2'));
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.text('Ngày chuyển: 02/11/2026'), findsOneWidget);

    await tester.enterText(find.byKey(const ValueKey('reference')), ' FT123 ');
    server.onWrite = (_) =>
        jsonResponse({...fixture('invoices_unpaid')[0], 'canReport': false, 'report': report('WAITING')}, 201);
    await tapText(tester, 'Gửi báo cáo');
    final write = server.writes.single;
    expect(write.url.path, endsWith('/me/invoices/45/payment-report'));
    expect(jsonDecode(write.body), {'amount': 2500000, 'transferredOn': '2026-11-02', 'reference': 'FT123'});
  });

  testWidgets('báo đã chuyển: không nhập mã thì gửi null; số tiền phải là số nguyên dương', (tester) async {
    await open(tester, {'canReport': true, 'report': null});
    await tapText(tester, 'Tôi đã chuyển khoản');
    final send = find.widgetWithText(FilledButton, 'Gửi báo cáo');
    await tester.enterText(find.byKey(const ValueKey('amount')), '0');
    await tester.pump();
    expect(tester.widget<FilledButton>(send).onPressed, isNull);
    await tester.enterText(find.byKey(const ValueKey('amount')), '1.200.000');
    await tester.pump();
    await tapText(tester, 'Gửi báo cáo');
    expect(jsonDecode(server.writes.single.body), {
      'amount': 1200000,
      'transferredOn': '2026-11-06',
      'reference': null,
    });
  });

  testWidgets('lỗi của máy chủ hiện đúng chữ máy chủ trả', (tester) async {
    await open(tester, {'canReport': true, 'report': null});
    await tapText(tester, 'Tôi đã chuyển khoản');
    server.onWrite = (_) =>
        jsonResponse({'code': 'REPORT_WAITING', 'message': 'Hóa đơn này đang có báo cáo chờ kiểm tra.'}, 409);
    await tapText(tester, 'Gửi báo cáo');
    expect(find.text('Hóa đơn này đang có báo cáo chờ kiểm tra.'), findsOneWidget);
  });

  testWidgets('đang chờ: số tiền, ngày chuyển và suất được giữ tới hạn', (tester) async {
    await open(tester, {'canReport': false, 'report': report('WAITING')});
    expect(find.text('Đang chờ quản lý KTX kiểm tra'), findsOneWidget);
    expect(find.textContaining('2.500.000'), findsWidgets);
    expect(find.textContaining('02/11/2026'), findsOneWidget);
    expect(find.text('Suất phòng được giữ tới 04/11/2026 08:00'), findsOneWidget);
    expect(find.text('Tôi đã chuyển khoản'), findsNothing);
  });

  testWidgets('đang chờ nhưng đơn đã hết hạn: không nói suất còn được giữ', (tester) async {
    await open(tester, {'status': 'CANCELLED', 'payment': null, 'canReport': false, 'report': report('WAITING')});
    expect(find.text('Đang chờ quản lý KTX kiểm tra'), findsOneWidget);
    expect(find.textContaining('Suất phòng được giữ'), findsNothing);
  });

  testWidgets('bị từ chối: lý do; báo lại được thì có nút, hết lượt thì mời tới văn phòng', (tester) async {
    await open(tester, {
      'canReport': true,
      'report': report('REJECTED', {'rejectReason': 'Không thấy khoản này trên sao kê'}),
    });
    expect(find.text('Quản lý KTX chưa thấy khoản bạn báo'), findsOneWidget);
    expect(find.text('Lý do: Không thấy khoản này trên sao kê'), findsOneWidget);
    expect(find.text('Tôi đã chuyển khoản'), findsOneWidget);
    expect(find.textContaining('văn phòng KTX'), findsNothing);

    await tester.pumpWidget(const SizedBox());
    await open(tester, {
      'canReport': false,
      'report': report('REJECTED', {'rejectReason': 'Không thấy khoản này trên sao kê'}),
    });
    expect(find.text('Hãy mang biên lai tới văn phòng KTX.'), findsOneWidget);
    expect(find.text('Tôi đã chuyển khoản'), findsNothing);
  });

  testWidgets('đã nhận tiền, hoặc bị từ chối mà hóa đơn đã trả đủ: không hiện gì', (tester) async {
    await open(tester, {'canReport': false, 'report': report('RECEIVED')});
    expect(find.textContaining('quản lý KTX'), findsNothing);

    await tester.pumpWidget(const SizedBox());
    await open(tester, {
      'status': 'PAID',
      'paidAmount': 2500000,
      'remaining': 0,
      'payment': null,
      'canReport': false,
      'report': report('REJECTED', {'rejectReason': 'Không thấy khoản này trên sao kê'}),
    });
    expect(find.text('Quản lý KTX chưa thấy khoản bạn báo'), findsNothing);
  });

  testWidgets('hóa đơn đăng ký vừa hết hạn, không còn hộp thanh toán, vẫn báo được', (tester) async {
    await open(tester, {'status': 'CANCELLED', 'payment': null, 'canReport': true, 'report': null});
    expect(find.text('Tôi đã chuyển khoản'), findsOneWidget);
  });

  testWidgets('ngày mặc định theo giờ Việt Nam: 18:30 UTC ngày 05/11 là ngày 06/11', (tester) async {
    server.data['/me/registration']['now'] = '2026-11-05T18:30:00Z';
    await open(tester, {'canReport': true, 'report': null});
    await tapText(tester, 'Tôi đã chuyển khoản');
    expect(find.text('Ngày chuyển: 06/11/2026'), findsOneWidget);
  });
}
