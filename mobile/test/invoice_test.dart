import 'dart:convert';

import 'package:app/format.dart';
import 'package:app/screens/invoice_detail.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gal/gal.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

final _png = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
);

void main() {
  late FakeServer server;
  late String? copied;
  late List<Uri> qrRequests;
  late http.Response Function() qrAnswer;
  late List<Uint8List> saved;

  setUp(() {
    server = FakeServer();
    copied = null;
    qrRequests = [];
    saved = [];
    qrAnswer = () => http.Response.bytes(_png, 200, headers: {'content-type': 'image/png'});
    qrClient = MockClient((r) async {
      qrRequests.add(r.url);
      return qrAnswer();
    });
    saveImage = (bytes, name) async => saved.add(bytes);
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') copied = call.arguments['text'] as String;
        return null;
      },
    );
  });

  Future<void> openInvoice(WidgetTester tester, String name) async {
    server.data['/me/invoices'] = fixture(name);
    await openApp(tester, server, tab: 'Hóa đơn');
    await tapText(tester, server.data['/me/invoices'][0]['code']);
  }

  Future<void> copy(WidgetTester tester, String name) async {
    final button = find.byTooltip('Sao chép $name');
    await tester.ensureVisible(button);
    await tester.pumpAndSettle();
    await tester.tap(button);
    await tester.pumpAndSettle();
  }

  testWidgets('chưa có hóa đơn', (tester) async {
    await openApp(tester, server, tab: 'Hóa đơn');
    expect(find.text('Bạn chưa có hóa đơn nào.'), findsOneWidget);
  });

  testWidgets('danh sách: số còn phải trả và hạn đứng đầu; quá hạn thì nói quá hạn', (tester) async {
    final invoices = server.data['/me/invoices'] = fixture('invoices_partial');
    final due = DateTime.parse(invoices[0]['dueAt']);
    server.data['/me/registration'] = fixture('registration_open')
      ..['now'] = due.subtract(const Duration(hours: 1)).toIso8601String();
    await openApp(tester, server, tab: 'Hóa đơn');
    expect(find.text('Còn phải trả'), findsOneWidget);
    expect(find.text(formatVnd(invoices[0]['remaining'])), findsOneWidget);
    expect(find.text('Hạn ${formatVn(due)}'), findsOneWidget);

    server.data['/me/registration']['now'] = due.add(const Duration(hours: 1)).toIso8601String();
    await tester.drag(find.text('Còn phải trả'), const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(find.text('Quá hạn ${formatVn(due)}'), findsOneWidget);
  });

  testWidgets('danh sách: hóa đơn đã trả ghi tổng tiền, không ghi hạn', (tester) async {
    final invoices = server.data['/me/invoices'] = fixture('invoices_paid');
    await openApp(tester, server, tab: 'Hóa đơn');
    expect(find.text('Số tiền'), findsOneWidget);
    expect(find.text(formatVnd(invoices[0]['amount'])), findsOneWidget);
    expect(find.textContaining('Hạn '), findsNothing);
  });

  testWidgets('còn nợ: từng khoản, thông tin chuyển khoản, ba nút sao chép', (tester) async {
    server.data['/me/registration'] = fixture('registration_renewal');
    await openInvoice(tester, 'invoices_unpaid');
    expect(find.text('Chưa thanh toán'), findsOneWidget);
    expect(find.text('Tiền phòng Phòng 4 người có điều hòa kỳ Spring2027'), findsOneWidget);
    expect(find.text('KTX DAI HOC FPT'), findsOneWidget);
    expect(find.textContaining('còn 23:59:59'), findsOneWidget);
    await copy(tester, 'số tài khoản');
    expect(copied, '0000000000');
    await copy(tester, 'số tiền');
    expect(copied, '2500000');
    await copy(tester, 'nội dung');
    expect(copied, 'SEVQR CS00000045');
    expect(find.text('Đã sao chép nội dung'), findsOneWidget);
  });

  testWidgets('chưa có giờ máy chủ: vẫn đủ thông tin chuyển khoản, chỉ không đếm ngược', (tester) async {
    server.data['/me/registration'] = null;
    server.data['/clock'] = null;
    await openInvoice(tester, 'invoices_unpaid');
    expect(find.text('KTX DAI HOC FPT'), findsOneWidget);
    expect(find.text('Hạn thanh toán'), findsOneWidget);
    expect(find.textContaining('còn 2'), findsNothing);
  });

  testWidgets('không có nút giả lập dù backend cho phép', (tester) async {
    await openInvoice(tester, 'invoices_unpaid');
    expect(server.data['/me/invoices'][0]['simulateEnabled'], isTrue);
    expect(find.textContaining(RegExp('giả lập', caseSensitive: false)), findsNothing);
  });

  testWidgets('hóa đơn quá hạn', (tester) async {
    await openInvoice(tester, 'invoices_unpaid'); // due 04/11, the recorded clock says 06/11
    expect(find.text('Đã quá hạn (04/11/2026 08:00)'), findsOneWidget);
  });

  testWidgets('trả một phần: còn lại, lịch sử giao dịch, QR theo số còn lại', (tester) async {
    await openInvoice(tester, 'invoices_partial');
    expect(find.text('Đã trả một phần'), findsOneWidget);
    expect(find.text('2.000.000 ₫'), findsWidgets);
    expect(find.text('Trả thiếu'), findsOneWidget);
    expect(find.text('03/11/2026 08:00'), findsOneWidget);
    expect(qrRequests.single.queryParameters['amount'], '2000000');
  });

  testWidgets('trả đủ: không còn QR', (tester) async {
    await openInvoice(tester, 'invoices_paid');
    expect(find.text('Đã thanh toán'), findsOneWidget);
    expect(find.byType(Image), findsNothing);
    expect(find.text('Nội dung chuyển khoản'), findsNothing);
    expect(qrRequests, isEmpty);
  });

  testWidgets('hủy có hoàn tiền', (tester) async {
    final invoices = fixture('invoices_paid');
    invoices[0]['status'] = 'CANCELLED';
    invoices[0]['transactions'][0]['refundDue'] = 500000;
    invoices[0]['transactions'][0]['refundedAmount'] = 500000;
    server.data['/me/invoices'] = invoices;
    await openApp(tester, server, tab: 'Hóa đơn');
    expect(find.text('Đã hủy — hoàn tiền'), findsOneWidget);
    await tapText(tester, invoices[0]['code']);
    expect(find.text('Cần hoàn 500.000 ₫ (đã hoàn)'), findsOneWidget);
  });

  testWidgets('QR: tải một lần, hiện và lưu cùng một ảnh', (tester) async {
    await openInvoice(tester, 'invoices_unpaid');
    expect(find.byType(Image), findsOneWidget);
    await tapText(tester, 'Lưu mã QR vào máy');
    expect(saved.single, _png);
    expect(qrRequests, hasLength(1));
    expect(find.text('Đã lưu mã QR vào thư viện ảnh'), findsOneWidget);
    await tester.pump(const Duration(seconds: 6)); // the poll rebuilds the screen
    expect(qrRequests, hasLength(1));
  });

  testWidgets('lưu QR bị từ chối quyền', (tester) async {
    saveImage = (_, _) async => throw GalException(
      type: GalExceptionType.permissionDenied,
      platformException: PlatformException(code: 'ACCESS_DENIED'),
      stackTrace: StackTrace.empty,
    );
    await openInvoice(tester, 'invoices_unpaid');
    await tapText(tester, 'Lưu mã QR vào máy');
    expect(find.text('Chưa lưu được: hãy cho phép CampusStay lưu ảnh trong Cài đặt của máy'), findsOneWidget);
  });

  testWidgets('lưu QR lỗi khác (máy đầy)', (tester) async {
    saveImage = (_, _) async => throw PlatformException(code: 'x');
    await openInvoice(tester, 'invoices_unpaid');
    await tapText(tester, 'Lưu mã QR vào máy');
    expect(find.text('Không lưu được mã QR vào máy'), findsOneWidget);
  });

  for (final (name, answer) in [
    ('lỗi máy chủ', () => http.Response('x', 500)),
    ('mất mạng', () => throw http.ClientException('down')),
    ('không phải ảnh', () => http.Response('<html>', 200, headers: {'content-type': 'text/html'})),
  ]) {
    testWidgets('ảnh QR $name: vẫn đủ thông tin để chuyển tay, không có nút lưu', (tester) async {
      qrAnswer = answer;
      await openInvoice(tester, 'invoices_unpaid');
      expect(find.text('Lưu mã QR vào máy'), findsNothing);
      expect(find.text('Không tải được mã QR. Hãy chuyển khoản theo thông tin bên dưới.'), findsOneWidget);
      expect(find.text('0000000000'), findsOneWidget);
      expect(find.text('SEVQR CS00000045'), findsOneWidget);
    });
  }

  testWidgets('đang mở mà trả xong thì tự thành "Đã thanh toán", QR biến mất', (tester) async {
    await openInvoice(tester, 'invoices_unpaid');
    server.data['/me/invoices'] = fixture('invoices_paid');
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('Đã thanh toán'), findsOneWidget);
    expect(find.byType(Image), findsNothing);
  });

  testWidgets('trả thêm một phần thì QR đổi theo số còn lại', (tester) async {
    await openInvoice(tester, 'invoices_unpaid');
    server.data['/me/invoices'] = fixture('invoices_partial');
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(qrRequests.map((u) => u.queryParameters['amount']), ['2500000', '2000000']);
  });

  testWidgets('đóng chi tiết thì ngừng hỏi lại', (tester) async {
    await openInvoice(tester, 'invoices_utility');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    final before = server.requests.length;
    await tester.pump(const Duration(seconds: 20));
    expect(server.requests, hasLength(before));
  });

  testWidgets('hóa đơn điện nước: đủ cách tính', (tester) async {
    await openInvoice(tester, 'invoices_utility');
    expect(find.text('Cách tính điện nước'), findsOneWidget);
    expect(find.text('DOM_B-101'), findsOneWidget);
    expect(find.text('270 kWh, định mức 200, vượt 70 × 3.500 ₫'), findsOneWidget);
    expect(find.text('21,6 m³, định mức 16, vượt 5,6 × 15.000 ₫'), findsOneWidget);
    expect(find.text('329.000 ₫'), findsOneWidget);
    expect(find.text('30/120'), findsOneWidget);
    expect(find.text('82.250 ₫'), findsWidgets);
  });

  testWidgets('QR hiện trong đơn đăng ký; hóa đơn chuyển sang đã trả khi đơn đổi trạng thái', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    server.data['/me/invoices'] = fixture('invoices_unpaid')..[0]['applicationId'] = 46;
    await openApp(tester, server, tab: 'Đăng ký');
    expect(find.text('Lưu mã QR vào máy'), findsOneWidget);
    server.data['/me/registration'] = fixture('registration_waiting');
    server.data['/me/invoices'] = fixture('invoices_paid')..[0]['applicationId'] = 46;
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('Đã thanh toán'), findsOneWidget);
    expect(find.text('Lưu mã QR vào máy'), findsNothing);
  });
}
