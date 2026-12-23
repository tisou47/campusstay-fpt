import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Future<void> open(WidgetTester tester, [String? registration]) async {
    if (registration != null) server.data['/me/registration'] = fixture(registration);
    await openApp(tester, server, tab: 'Đăng ký');
  }

  http.Response error(int status, String code, String message) =>
      jsonResponse({'code': code, 'message': message}, status);

  /// Opens the dialog of the first room type.
  Future<void> startHold(WidgetTester tester) async {
    await tester.ensureVisible(find.text('Giữ chỗ').first);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Giữ chỗ').first);
    await tester.pumpAndSettle();
  }

  Future<void> confirmHold(WidgetTester tester) async {
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.text('Giữ chỗ')));
    await tester.pumpAndSettle();
  }

  testWidgets('không có kỳ mở', (tester) async {
    server.data['/me/registration']['term'] = null;
    await open(tester);
    expect(find.text('Hiện chưa có kỳ nào mở đăng ký ký túc xá.'), findsOneWidget);
  });

  testWidgets('ngoài đợt đăng ký', (tester) async {
    server.data['/me/registration']
      ..['phase'] = 'CLOSED'
      ..['phaseClosesAt'] = null
      ..['nextOpensAt'] = '2026-12-01T01:00:00Z';
    await open(tester);
    expect(find.text('Hiện không trong đợt đăng ký. Đợt tiếp theo mở lúc 01/12/2026 08:00.'), findsOneWidget);
    expect(find.text('Giữ chỗ'), findsNothing);
  });

  testWidgets('đợt gia hạn: giữ được giường', (tester) async {
    await open(tester, 'registration_renewal');
    expect(find.text('Đợt gia hạn'), findsOneWidget);
    expect(find.text('Giữ giường hiện tại DOM_A-101 / B2'), findsOneWidget);
    expect(find.text('Giữ chỗ'), findsNothing);
    server.onWrite = (_) {
      server.data['/me/registration'] = fixture('registration_renewal_pending');
      return jsonResponse({}, 201);
    };
    await tapText(tester, 'Gia hạn');
    expect(jsonDecode(server.writes.single.body), {'type': 'RENEWAL', 'termId': 2});
    expect(find.text('Đã giữ giường cũ cho bạn'), findsOneWidget);
    expect(find.text('Đơn đăng ký của bạn'), findsOneWidget);
    expect(find.text('Tạo nhóm'), findsNothing); // a renewal has no group
  });

  testWidgets('đợt gia hạn: không giữ được thì đăng ký mới cùng loại phòng', (tester) async {
    server.data['/me/registration'] = fixture('registration_renewal')
      ..['renewal']['eligible'] = false
      ..['renewal']['reason'] = 'giường đang bảo trì';
    await open(tester);
    expect(find.text('Không gia hạn được giường DOM_A-101 / B2: giường đang bảo trì.'), findsOneWidget);
    expect(find.text('Giữ chỗ'), findsNothing);
    await tapText(tester, 'Đăng ký loại phòng khác');
    expect(find.text('Giữ chỗ'), findsOneWidget);
    expect(find.text('Phòng 4 người có điều hòa'), findsOneWidget);
  });

  testWidgets('đợt gia hạn: loại phòng cũ chưa mở thì không mời đăng ký loại khác (dòng 19)', (tester) async {
    final reg = server.data['/me/registration'] = fixture('registration_renewal')
      ..['renewal']['eligible'] = false
      ..['renewal']['price'] = null
      ..['renewal']['reason'] = 'giường đang bảo trì';
    reg['roomTypes'].removeAt(0);
    await open(tester);
    expect(find.text('Đăng ký loại phòng khác'), findsNothing);
    expect(find.text('Loại phòng cũ chưa mở ở kỳ này. Đăng ký mới mở lúc 05/11/2026 18:00.'), findsOneWidget);
  });

  testWidgets('điểm uy tín dưới mức: nói rõ và khóa nút', (tester) async {
    const message = 'Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX.';
    server.data['/me/registration']['creditScore'] = 45;
    await open(tester);
    expect(find.text(message), findsOneWidget);
    expect(enabled(tester, 'Giữ chỗ'), isFalse);

    server.data['/me/registration'] = fixture('registration_renewal')..['creditScore'] = 45;
    await tester.drag(find.text(message), const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(find.text(message), findsOneWidget);
    expect(enabled(tester, 'Gia hạn'), isFalse);
  });

  testWidgets('điểm thấp mà giường cũ cũng mất: không mời đăng ký loại khác', (tester) async {
    server.data['/me/registration'] = fixture('registration_renewal')
      ..['creditScore'] = 45
      ..['renewal']['eligible'] = false
      ..['renewal']['reason'] = 'giường đang bảo trì';
    await open(tester);
    expect(find.text('Không gia hạn được giường DOM_A-101 / B2: giường đang bảo trì.'), findsOneWidget);
    expect(find.textContaining('Bạn vẫn được đăng ký'), findsNothing);
    expect(find.text('Đăng ký loại phòng khác'), findsNothing);
  });

  testWidgets('máy ngủ quá hạn giữ chỗ lúc mất mạng: mở lại thấy hết hạn (dòng 77)', (tester) async {
    await open(tester, 'registration_pending_group');
    expect(find.textContaining('còn 23:59:5'), findsOneWidget);
    server.down = true;
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    slept = const Duration(hours: 25); // the boot clock ran on, no timer fired
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(find.textContaining('còn đã hết'), findsNothing);
    expect(find.text('đã hết hạn (07/11/2026 08:00)'), findsOneWidget);
  });

  testWidgets('đã có đơn thì không nhắc điểm thấp', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group')..['creditScore'] = 45;
    await open(tester);
    expect(find.textContaining('Điểm uy tín của bạn'), findsNothing);
  });

  testWidgets('đang giữ chỗ mà hóa đơn lỗi thì nói rõ, thử lại được', (tester) async {
    server.data['/me/invoices'] = null;
    await open(tester, 'registration_pending_group');
    expect(find.text('Không tải được hóa đơn để thanh toán.'), findsOneWidget);
    server.data['/me/invoices'] = fixture('invoices_unpaid')
      ..[0]['applicationId'] = server.data['/me/registration']['current']['id'];
    await tapText(tester, 'Thử lại');
    expect(find.text('Không tải được hóa đơn để thanh toán.'), findsNothing);
    expect(find.textContaining('Hóa đơn '), findsWidgets);
  });

  testWidgets('đợt đăng ký mới mà chưa có loại phòng nào', (tester) async {
    server.data['/me/registration']['roomTypes'].clear();
    await open(tester);
    expect(find.text('Chưa có loại phòng nào mở đăng ký ở kỳ này.'), findsOneWidget);
  });

  testWidgets('hộp giữ chỗ mở lại luôn từ đầu, không giữ lựa chọn cũ (dòng 20)', (tester) async {
    await open(tester);
    await startHold(tester);
    await tapText(tester, 'Vào nhóm bằng mã');
    await tester.enterText(find.byType(TextField), 'ABC123');
    await tapText(tester, 'Đóng');
    await startHold(tester);
    expect(find.byType(TextField), findsNothing);
    await confirmHold(tester);
    expect(jsonDecode(server.writes.single.body), {'type': 'NEW', 'termId': 2, 'roomTypeId': 1});
  });

  testWidgets('đợt gia hạn: không thuộc diện', (tester) async {
    await open(tester, 'registration_renewal_not_for_me');
    expect(
      find.text('Đang trong đợt gia hạn, chỉ dành cho sinh viên đang ở kỳ trước. Đăng ký mới mở lúc 05/11/2026 18:00.'),
      findsOneWidget,
    );
    expect(find.text('Giữ chỗ'), findsNothing);
  });

  testWidgets('đợt đăng ký mới: loại phòng, giá, suất; hết suất thì khóa nút', (tester) async {
    server.data['/me/registration']['roomTypes'].removeRange(1, 3);
    server.data['/me/registration']['roomTypes'][0]['remaining'] = 0;
    await open(tester);
    expect(find.text('Đợt đăng ký mới'), findsOneWidget);
    expect(find.textContaining('2.500.000 ₫'), findsOneWidget);
    expect(find.text('Hết suất'), findsOneWidget);
    expect(enabled(tester, 'Giữ chỗ'), isFalse);
  });

  testWidgets('không đủ điều kiện thì khóa nút', (tester) async {
    server.data['/me/registration']['eligible'] = false;
    await open(tester);
    expect(find.text('Chỉ sinh viên đang học mới được đăng ký ở ký túc xá.'), findsOneWidget);
    expect(enabled(tester, 'Giữ chỗ'), isFalse);
  });

  testWidgets('chưa làm khảo sát thì có lời nhắc mở khảo sát', (tester) async {
    server.data['/me/registration']['surveyDone'] = false;
    await open(tester);
    await tapText(tester, 'Làm khảo sát');
    expect(find.text('Lưu câu trả lời'), findsOneWidget);
  });

  testWidgets('giữ chỗ một mình', (tester) async {
    await open(tester);
    await startHold(tester);
    expect(server.writes, isEmpty);
    server.onWrite = (_) {
      server.data['/me/registration'] = fixture('registration_pending_group')..['current']['group'] = null;
      return jsonResponse({}, 201);
    };
    await confirmHold(tester);
    expect(jsonDecode(server.writes.single.body), {'type': 'NEW', 'termId': 2, 'roomTypeId': 1});
    expect(find.text('Đang giữ chỗ, chờ thanh toán'), findsOneWidget);
    expect(find.text('Giữ chỗ'), findsNothing);
  });

  testWidgets('tạo nhóm khi giữ chỗ', (tester) async {
    await open(tester);
    await startHold(tester);
    await tapText(tester, 'Tạo nhóm mới (nhận mã để gửi cho bạn bè)');
    await confirmHold(tester);
    expect(jsonDecode(server.writes.single.body)['group'], {'create': true});
  });

  testWidgets('vào nhóm bằng mã: tự viết hoa, đủ 6 ký tự mới bấm được', (tester) async {
    await open(tester);
    await startHold(tester);
    await tapText(tester, 'Vào nhóm bằng mã');
    await tester.enterText(find.byType(TextField), 'ab12c');
    await tester.pumpAndSettle();
    await confirmHold(tester);
    expect(server.writes, isEmpty);
    await tester.enterText(find.byType(TextField), 'ab12cd');
    await tester.pumpAndSettle();
    await confirmHold(tester);
    expect(jsonDecode(server.writes.single.body)['group'], {'code': 'AB12CD'});
  });

  testWidgets('đóng hộp giữ chỗ thì không gửi gì', (tester) async {
    await open(tester);
    await startHold(tester);
    await tapText(tester, 'Đóng');
    expect(server.writes, isEmpty);
  });

  testWidgets('vừa hết suất: hiện câu của backend, số suất tải lại', (tester) async {
    server.data['/me/registration']['roomTypes'].removeRange(1, 3);
    await open(tester);
    server.onWrite = (_) {
      server.data['/me/registration']['roomTypes'][0]['remaining'] = 0;
      return error(409, 'QUOTA_EXHAUSTED', 'Loại phòng này đã hết suất');
    };
    await startHold(tester);
    await confirmHold(tester);
    expect(find.text('Loại phòng này đã hết suất'), findsOneWidget);
    expect(find.text('Hết suất'), findsOneWidget);
  });

  testWidgets('đã có đơn từ trước (ALREADY_APPLIED): hiện đơn đó', (tester) async {
    await open(tester);
    server.onWrite = (_) {
      server.data['/me/registration'] = fixture('registration_pending_group');
      return error(409, 'ALREADY_APPLIED', 'Bạn đã có đơn trong kỳ này');
    };
    await startHold(tester);
    await confirmHold(tester);
    expect(find.text('Bạn đã có đơn trong kỳ này'), findsOneWidget);
    expect(find.text('Đơn đăng ký của bạn'), findsOneWidget);
  });

  testWidgets('đơn đang giữ chỗ: hạn đếm ngược, nhóm, thông tin chuyển khoản', (tester) async {
    server.data['/me/invoices'] = fixture('invoices_unpaid')..[0]['applicationId'] = 46;
    await open(tester, 'registration_pending_group');
    expect(find.textContaining('23:59:59'), findsOneWidget);
    await tester.pump(const Duration(seconds: 1));
    expect(find.textContaining('23:59:59'), findsNothing);
    expect(find.textContaining('23:59:5'), findsOneWidget);
    expect(find.text('HWP6X2'), findsOneWidget);
    expect(find.textContaining('Huỳnh Đức Nam (SE200035)'), findsOneWidget);
    expect(find.text('Trưởng nhóm'), findsOneWidget);
    expect(find.text('Chưa thanh toán'), findsWidgets);
    expect(find.text('SEVQR CS00000045'), findsOneWidget);
  });

  testWidgets('hủy đơn phải xác nhận', (tester) async {
    await open(tester, 'registration_pending_group');
    await tapText(tester, 'Hủy đơn');
    expect(find.text('Hủy đơn và trả lại suất?'), findsOneWidget);
    await tapText(tester, 'Không');
    expect(server.writes, isEmpty);
    await tapText(tester, 'Hủy đơn');
    server.onWrite = (_) => jsonResponse(server.data['/me/registration'] = fixture('registration_open'));
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.text('Hủy đơn')));
    await tester.pumpAndSettle();
    expect(FakeServer.path(server.writes.single), '/me/applications/46/cancel');
    expect(find.text('Đã hủy đơn'), findsOneWidget);
    expect(find.text('Giữ chỗ'), findsWidgets);
  });

  testWidgets('rời nhóm phải xác nhận, rồi tạo hoặc vào nhóm khác', (tester) async {
    await open(tester, 'registration_pending_group');
    await tapText(tester, 'Rời nhóm');
    server.onWrite = (_) {
      server.data['/me/registration']['current']['group'] = null;
      return jsonResponse({});
    };
    await tester.tap(find.descendant(of: find.byType(AlertDialog), matching: find.text('Rời nhóm')));
    await tester.pumpAndSettle();
    expect(
      (server.writes.single.method, FakeServer.path(server.writes.single)),
      ('DELETE', '/me/applications/46/group'),
    );
    expect(enabled(tester, 'Vào nhóm'), isFalse);
    await tester.ensureVisible(find.byType(TextField));
    await tester.enterText(find.byType(TextField), 'xyz789');
    await tester.pumpAndSettle();
    await tapText(tester, 'Vào nhóm');
    expect(jsonDecode(server.writes.last.body), {'code': 'XYZ789'});
    await tapText(tester, 'Tạo nhóm');
    expect(jsonDecode(server.writes.last.body), {'create': true});
  });

  testWidgets('hết giờ giữ chỗ thì tự tải lại', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group')
      ..['current']['holdExpiresAt'] = '2026-11-06T01:00:39Z';
    await open(tester);
    server.data['/me/registration'] = fixture('registration_open');
    await tester.pump(const Duration(seconds: 3));
    await tester.pumpAndSettle();
    expect(find.text('Đơn đăng ký của bạn'), findsNothing);
    expect(find.text('Giữ chỗ'), findsWidgets);
  });

  testWidgets('đã trả, chờ xếp phòng: hết QR, hết nút hủy, vẫn đổi được nhóm', (tester) async {
    await open(tester, 'registration_waiting');
    expect(find.text('Đã thanh toán'), findsOneWidget);
    expect(find.textContaining('Chờ xếp phòng'), findsOneWidget);
    expect(find.text('Hủy đơn'), findsNothing);
    expect(find.text('Rời nhóm'), findsOneWidget);
  });

  testWidgets('gia hạn đã trả: giữ đúng giường', (tester) async {
    await open(tester, 'registration_allocated');
    expect(find.text('Bạn giữ giường DOM_A-101 / B2'), findsOneWidget);
  });

  testWidgets('trả muộn: báo hoàn tiền', (tester) async {
    server.data['/me/registration'] = fixture('registration_waiting')..['current']['status'] = 'LATE_PAYMENT_HOLD';
    await open(tester);
    expect(find.text('Bạn đã trả sau hạn giữ chỗ và loại phòng này đã hết suất'), findsOneWidget);
    expect(find.text('Quản lý KTX sẽ hoàn lại tiền cho bạn.'), findsOneWidget);
  });

  testWidgets('trạng thái đơn lạ không làm hỏng màn', (tester) async {
    server.data['/me/registration'] = fixture('registration_waiting')..['current']['status'] = 'BRAND_NEW';
    await open(tester);
    expect(find.text('Trạng thái khác, hãy cập nhật ứng dụng'), findsOneWidget);
  });

  testWidgets('mất mạng ngay khi giữ chỗ: không còn nút cũ để bấm, Thử lại thì thấy đơn', (tester) async {
    await open(tester);
    await startHold(tester);
    server.down = true;
    await confirmHold(tester);
    expect(find.text('Giữ chỗ'), findsNothing);
    server.down = false;
    server.data['/me/registration'] = fixture('registration_pending_group');
    await tapText(tester, 'Thử lại');
    expect(find.text('Đơn đăng ký của bạn'), findsOneWidget);
    expect(server.writes, hasLength(1));
  });

  testWidgets('lát 25: điểm vừa bị trừ sau khi mở màn, gia hạn bị từ chối thì hiện câu của máy chủ', (tester) async {
    const low = 'Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX';
    server.data['/me/registration'] = fixture('registration_renewal');
    await open(tester);
    expect(find.text('Giữ giường hiện tại DOM_A-101 / B2'), findsOneWidget);
    server.onWrite = (_) => error(422, 'CREDIT_TOO_LOW', low);
    await tapText(tester, 'Gia hạn');
    expect(find.text(low), findsOneWidget);
  });

  testWidgets('đợt 2: ghi ngày vào ở; giá của đơn là giá từ ngày vào ở', (tester) async {
    server.data['/me/registration'] = fixture('registration_open')..['moveInOn'] = '2027-01-25';
    await open(tester);
    expect(find.text('Đợt 2'), findsOneWidget);
    expect(find.text('Đợt 2, vào ở từ 25/01/2027, giá tính cho số ngày còn lại của kỳ.'), findsOneWidget);
  });

  testWidgets('đợt 2: đơn ghi Giá từ ngày vào ở và ngày vào ở; đơn đợt 1 như cũ', (tester) async {
    final reg = fixture('registration_waiting');
    (reg['current'] as Map)['moveInOn'] = '2027-01-25';
    server.data['/me/registration'] = reg;
    await open(tester);
    expect(find.text('Giá từ ngày vào ở'), findsOneWidget);
    expect(find.text('25/01/2027'), findsOneWidget);
    expect(find.text('Giá cả kỳ'), findsNothing);
  });

  testWidgets('đợt 1: không có chữ đợt 2', (tester) async {
    await open(tester, 'registration_waiting');
    expect(find.text('Giá cả kỳ'), findsOneWidget);
    expect(find.textContaining('Đợt 2'), findsNothing);
  });
}
