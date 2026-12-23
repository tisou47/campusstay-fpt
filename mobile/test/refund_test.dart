import 'dart:convert';

import 'package:app/banks.dart';
import 'package:app/models.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

const _enter = 'Nhập số tài khoản nhận tiền hoàn';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Future<void> openProfile(WidgetTester tester) async {
    await openApp(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Hồ sơ');
  }

  Finder field(String label) => find.widgetWithText(TextField, label);

  Future<void> type(WidgetTester tester, String label, String text) async {
    await tester.enterText(field(label), text);
    await tester.pumpAndSettle();
  }

  Map<String, dynamic> body(http.Request r) => jsonDecode(utf8.decode(r.bodyBytes));

  group('danh sách ngân hàng', () {
    test('BIN 6 số, không trùng', () {
      expect(banks, hasLength(49));
      expect(banks.map((b) => b.bin).toSet(), hasLength(banks.length));
      for (final b in banks) {
        expect(b.bin, matches(r'^\d{6}$'));
      }
    });

    test('tìm không dấu, theo tên ngắn trước, theo tên đầy đủ và theo mã', () {
      expect(findBanks('viet').first.shortName, 'VietinBank');
      expect(findBanks('ngoai thuong').first.shortName, 'Vietcombank');
      expect(findBanks(' Ngoại Thương ').first.shortName, 'Vietcombank');
      expect(findBanks('970422').single.shortName, 'MBBank');
      expect(findBanks('không có'), isEmpty);
      expect(findBanks(''), hasLength(banks.length));
    });

    test('mã lạ thì hiện mã', () {
      expect((bankName('970436'), bankName('999999')), ('Vietcombank', '999999'));
    });
  });

  group('số tài khoản', () {
    testWidgets('nhập mới từ Hồ sơ: chọn ngân hàng có ô tìm, lưu xong thì hiện ở Hồ sơ', (tester) async {
      await openProfile(tester);
      await tapText(tester, _enter);
      expect(enabled(tester, 'Lưu'), isFalse);
      expect(find.textContaining('cọc'), findsNothing);
      await tapText(tester, 'Chọn ngân hàng');
      await type(tester, 'Tìm ngân hàng', 'viet');
      await tapText(tester, 'VietinBank');
      await type(tester, 'Số tài khoản', '0123 456 789');
      await type(tester, 'Tên chủ tài khoản', ' NGUYEN VAN TEST ');
      server.onWrite = (_) {
        server.data['/me/refund-account'] = {...fixture('account'), 'bankBin': '970415'};
        return jsonResponse(server.data['/me/refund-account']);
      };
      await tapText(tester, 'Lưu');
      final sent = server.writes.single;
      expect((sent.method, FakeServer.path(sent)), ('PUT', '/me/refund-account'));
      expect(body(sent), {'bankBin': '970415', 'accountNo': '0123456789', 'holderName': 'NGUYEN VAN TEST'});
      expect(find.text('Đã lưu số tài khoản'), findsOneWidget);
      expect(find.text('VietinBank'), findsOneWidget);
      expect(find.text('0123456789'), findsOneWidget);
    });

    testWidgets('6 đến 20 chữ số, tên từ 1 đến 100 ký tự', (tester) async {
      server.data['/me/refund-account'] = fixture('account');
      await openProfile(tester);
      await tapText(tester, 'Sửa số tài khoản');
      for (final (text, ok) in [
        ('12345', false),
        ('123456', true),
        ('1' * 20, true),
        ('1' * 21, false),
        ('12345A', false),
        ('', false),
      ]) {
        await type(tester, 'Số tài khoản', text);
        expect(enabled(tester, 'Lưu'), ok, reason: text);
        expect(find.text('Số tài khoản gồm 6 đến 20 chữ số'), ok || text.isEmpty ? findsNothing : findsOneWidget);
      }
      await type(tester, 'Số tài khoản', '123456');
      for (final (text, ok) in [('   ', false), ('A' * 100, true), ('A' * 101, false)]) {
        await type(tester, 'Tên chủ tài khoản', text);
        expect(enabled(tester, 'Lưu'), ok, reason: text);
      }
    });

    testWidgets('sửa: điền sẵn số cũ, ngân hàng lạ hiện mã; bị khóa thì hiện câu của máy chủ và giữ chữ', (
      tester,
    ) async {
      server.data['/me/refund-account'] = {...fixture('account'), 'bankBin': '999999'};
      await openProfile(tester);
      expect(find.text('999999'), findsOneWidget);
      await tapText(tester, 'Sửa số tài khoản');
      expect(find.text('999999'), findsOneWidget);
      expect(find.text('NGUYEN VAN TEST'), findsOneWidget);
      await type(tester, 'Số tài khoản', '99887766');
      const locked = 'Quản lý KTX đang chuyển tiền hoàn vào tài khoản cũ, chưa sửa được số tài khoản';
      server.onWrite = (_) => jsonResponse({'code': 'REFUND_ACCOUNT_LOCKED', 'message': locked}, 409);
      await tapText(tester, 'Lưu');
      expect(find.text(locked), findsOneWidget);
      expect(find.text('99887766'), findsOneWidget);
      expect(server.writes, hasLength(1));
    });

    testWidgets('chưa tải được thì không cho nhập đè', (tester) async {
      server.data['/me/refund-account'] = null;
      await openProfile(tester);
      expect(find.text(_enter), findsNothing);
      expect(find.text('Sửa số tài khoản'), findsNothing);
    });
  });

  group('tiến độ hoàn', () {
    Future<void> open(
      WidgetTester tester,
      String progress, {
      Map<String, Object?> change = const {},
      String? settlement,
      void Function(dynamic progress)? edit,
    }) async {
      final json = fixture(progress);
      edit?.call(json);
      server.data['/me/stays'] = [
        {...fixture('stays_review')[0], 'reviewDueAt': '2026-11-07T01:00:00Z', ...change},
      ];
      server.data['/me/bookings/5/refund-progress'] = json;
      server.data['/me/bookings/5/settlement'] = settlement == null
          ? jsonResponse({'code': 'INVALID_STATE', 'message': 'Chưa có bảng kê'}, 409)
          : fixture(settlement);
      await tester.pumpWidget(const SizedBox()); // a test may open the app more than once
      await openApp(tester, server, tab: 'Phòng');
      await tapText(tester, switch (change['status']) {
        'CHECKOUT_PENDING' => 'Tiến độ hoàn tiền',
        'CHECKED_OUT' => 'DOM_B-102 / B1',
        _ => 'Xem bảng kê',
      });
    }

    /// How many steps are reached.
    void expectReached(int n) {
      expect(find.byIcon(Icons.check_circle), findsNWidgets(n));
      expect(find.byIcon(Icons.radio_button_unchecked), findsNWidgets(5 - n));
    }

    testWidgets('mới trả phòng: một bước, chưa có bảng kê; thiếu số tài khoản thì có nút nhập', (tester) async {
      await open(tester, 'progress_left', change: {'status': 'CHECKOUT_PENDING', 'reviewDueAt': null});
      expectReached(1);
      expect(find.text('Đã trả phòng'), findsOneWidget);
      expect(find.text('03/11/2026 08:03'), findsOneWidget);
      expect(find.text('Số thực nhận'), findsNothing);
      await tapText(tester, _enter);
      expect(find.text('Chọn ngân hàng'), findsOneWidget);
    });

    testWidgets('có bảng kê: chờ bạn xác nhận', (tester) async {
      await open(tester, 'progress_waiting', settlement: 'settlement_review');
      expectReached(3);
      expect(find.text('Chờ bạn xác nhận'), findsOneWidget);
      expect(find.text('Số thực nhận'), findsOneWidget);
    });

    testWidgets('đang khiếu nại: nói đúng ai khiếu nại', (tester) async {
      void dispute(dynamic p) =>
          p['steps'][2] = {'code': 'DISPUTED', 'label': 'Đang khiếu nại', 'at': '2026-11-04T01:00:00Z'};
      for (final (mine, label) in [(true, 'Đang khiếu nại'), (false, 'Bạn cùng phòng đang khiếu nại')]) {
        await open(
          tester,
          'progress_waiting',
          settlement: 'settlement_review',
          change: {'disputedAt': '2026-11-04T01:00:00Z', 'disputed': mine},
          edit: dispute,
        );
        expectReached(3);
        expect(find.text(label), findsOneWidget);
      }
      // decided since
      await open(
        tester,
        'progress_settled',
        settlement: 'settlement_final',
        change: {'status': 'CHECKED_OUT', 'reviewDueAt': null},
        edit: dispute,
      );
      expectReached(4);
      expect(find.text('Có khiếu nại'), findsOneWidget);
    });

    testWidgets('đã quyết toán, rồi quản lý KTX đã chuyển: đủ 5 bước, hết cảnh báo số tài khoản', (tester) async {
      const done = {'status': 'CHECKED_OUT', 'reviewDueAt': null};
      await open(tester, 'progress_settled', settlement: 'settlement_final', change: done);
      expectReached(4);
      expect(find.text(_enter), findsOneWidget);
      await open(
        tester,
        'progress_settled',
        settlement: 'settlement_final',
        change: done,
        edit: (p) => p['steps'][4]['at'] = '2026-11-04T17:00:00Z',
      );
      expectReached(5);
      expect(find.text('Quản lý KTX đã chuyển'), findsOneWidget);
      expect(find.text('05/11/2026'), findsOneWidget); // the manager enters a day, not a time
      expect(find.text(_enter), findsNothing);
    });

    testWidgets('có số tài khoản rồi thì không cảnh báo', (tester) async {
      server.data['/me/refund-account'] = fixture('account');
      await open(tester, 'progress_waiting', settlement: 'settlement_review');
      expect(find.text(_enter), findsNothing);
    });

    testWidgets('không có tiền hoàn: nói rõ, không đòi số tài khoản', (tester) async {
      await open(
        tester,
        'progress_settled',
        settlement: 'settlement_final',
        change: {'status': 'CHECKED_OUT', 'reviewDueAt': null},
      );
      server.data['/me/bookings/5/settlement']['finalSettlement'].addAll({'refundAmount': 0, 'roomRefundAmount': 0});
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(find.text('Không có tiền hoàn cần chuyển'), findsOneWidget);
      expect(find.text(_enter), findsNothing);
    });

    testWidgets('rộng 360, cỡ chữ 1,3 không tràn', (tester) async {
      tester.platformDispatcher.textScaleFactorTestValue = 1.3;
      addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
      server.data['/me/stays'] = fixture('stays_review');
      server.data['/me/bookings/5/refund-progress'] = fixture('progress_waiting');
      server.data['/me/bookings/5/settlement'] = fixture('settlement_review');
      await openApp(tester, server, size: const Size(360, 640), tab: 'Phòng');
      await tapText(tester, 'Xem bảng kê');
      await tapText(tester, _enter);
      await tapText(tester, 'Chọn ngân hàng');
      await type(tester, 'Tìm ngân hàng', 'viet');
      expect(find.text('VietinBank'), findsOneWidget);
    });
  });

  group('việc tiếp theo', () {
    setUp(() => server.data['/me/registration'] = fixture('registration_closed'));

    testWidgets('có tiền hoàn chờ chuyển mà chưa có số tài khoản: mở thẳng màn nhập', (tester) async {
      server.data['/me/refunds'] = fixture('refunds');
      await openApp(tester, server);
      expect(find.text(_enter), findsOneWidget);
      await tapText(tester, 'Mở');
      expect(find.text('Chọn ngân hàng'), findsOneWidget);
    });

    testWidgets('tiền chuyển khoản thừa cũng cần số tài khoản', (tester) async {
      final invoices = fixture('invoices_paid') as List;
      invoices[0]['transactions'][0].addAll({'refundDue': 50000, 'refundedAmount': 0});
      server.data['/me/invoices'] = invoices;
      await openApp(tester, server);
      expect(find.text(_enter), findsOneWidget);
    });

    testWidgets('đã có số tài khoản, hoặc đã chuyển hết: không nhắc', (tester) async {
      server.data['/me/refunds'] = fixture('refunds');
      server.data['/me/refund-account'] = fixture('account');
      await openApp(tester, server);
      expect(find.text(_enter), findsNothing);

      server.data['/me/refund-account'] = http.Response('', 204);
      for (final r in server.data['/me/refunds']) {
        r['refundedAt'] = '2026-11-04T17:00:00Z';
      }
      await tester.pumpWidget(const SizedBox());
      await openApp(tester, server);
      expect(find.text(_enter), findsNothing);
    });
  });

  test('tài khoản và tiến độ đọc đúng trường', () {
    final account = RefundAccount.fromJson(fixture('account'));
    expect((account.bankBin, account.accountNo, account.holderName), ('970436', '0123456789', 'NGUYEN VAN TEST'));
  });
}
