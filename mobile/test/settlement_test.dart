import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

const _reason = 'Đèn trần đã cháy từ trước khi tôi vào ở';

void main() {
  late FakeServer server;
  late Map<String, dynamic> statement;

  // Recorded 3 days before the deadline of the statement, 06/11/2026 08:03; the fake server's clock says 08:00 that day.
  Map<String, dynamic> review([Map<String, Object?> changes = const {}]) => {
    ...fixture('stays_review')[0],
    'reviewDueAt': '2026-11-07T01:00:00Z',
    ...changes,
  };
  Map<String, dynamic> roommate([Map<String, Object?> damage = const {}]) {
    final stay = fixture('stays_shared')[0] as Map<String, dynamic>;
    stay['sharedDamages'][0] = {...stay['sharedDamages'][0], 'dueAt': '2026-11-07T01:00:00Z', ...damage};
    return stay;
  }

  setUp(() {
    statement = fixture('settlement_review');
    server = FakeServer()
      ..data['/me/stays'] = [review()]
      ..data['/me/bookings/5/settlement'] = statement
      ..data['/me/bookings/5/refund-progress'] = fixture('progress_waiting');
    server.data['/files/${statement['photoIds'][0]}'] = http.Response.bytes(
      File('test/rotated.jpg').readAsBytesSync(),
      200,
    );
  });

  Future<void> open(WidgetTester tester) async {
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Xem bảng kê');
  }

  /// The answer a row gives to [label].
  Finder row(String label, String value) => find.descendant(
    of: find.ancestor(of: find.text(label), matching: find.byType(Row)).first,
    matching: find.text(value),
  );

  Future<void> write(WidgetTester tester, String text) async {
    await tester.enterText(find.byType(TextField), text);
    await tester.pumpAndSettle();
  }

  Map<String, dynamic> body(http.Request r) => jsonDecode(utf8.decode(r.bodyBytes));

  group('bảng kê', () {
    testWidgets('món quản lý đã miễn thì ghi rõ', (tester) async {
      statement['waivedItems'] = ['CEILING_LIGHT'];
      await open(tester);
      expect(find.text('Đèn trần: Mất'), findsOneWidget);
      expect(find.text('Được miễn, không tính tiền'), findsOneWidget);
    });

    testWidgets('bảng kê cũ có cọc: đủ dòng, số thực nhận, mục bị tính và ảnh nhân viên', (tester) async {
      await open(tester);
      expect(row('Tiền cọc', '500.000 ₫'), findsOneWidget);
      expect(row('Trừ bồi thường', '-75.000 ₫'), findsOneWidget);
      expect(row('Trừ tiền ở quá hạn', '0 ₫'), findsOneWidget);
      expect(row('Trừ điện nước, chênh lệch phòng chưa trả', '0 ₫'), findsOneWidget);
      expect(row('Hoàn tiền phòng', '630.000 ₫'), findsOneWidget);
      expect(row('Số thực nhận', '1.055.000 ₫'), findsOneWidget);
      expect(find.textContaining('thành hóa đơn'), findsNothing);
      expect(find.text('Đèn trần: Mất'), findsOneWidget);
      expect(find.text('Nhân viên xác nhận'), findsOneWidget);
      expect(find.textContaining('Được miễn'), findsNothing);
      // it was already broken at check-in, so it costs nothing
      expect(find.textContaining('Bàn học'), findsNothing);
      expect(find.bySemanticsLabel('Ảnh biên bản'), findsOneWidget);
      expect(find.textContaining('trước 07/11/2026 08:00'), findsOneWidget);
      expect(find.textContaining('hệ thống tự quyết toán'), findsOneWidget);
    });

    testWidgets('bảng kê cũ, cọc không đủ: phần thiếu thành hóa đơn', (tester) async {
      statement['statement'].addAll({
        'damageAmount': 600000,
        'refundAmount': 0,
        'damageInvoiceAmount': 100000,
        'overstayDays': 2,
        'overstayAmount': 63000,
        'overstayInvoiceAmount': 63000,
        'roomRefundAmount': 0,
      });
      await open(tester);
      expect(row('Trừ tiền ở quá hạn (2 ngày)', '-63.000 ₫'), findsOneWidget);
      expect(row('Số thực nhận', '0 ₫'), findsOneWidget);
      expect(find.text('Còn thiếu 163.000 ₫, sẽ thành hóa đơn'), findsOneWidget);
    });

    testWidgets('bảng kê cũ, ở tiếp kỳ sau: giữ cọc, tiền bồi thường thành hóa đơn', (tester) async {
      statement['statement'].addAll({'continuing': true, 'refundAmount': 0, 'damageInvoiceAmount': 75000});
      await open(tester);
      expect(row('Tiền cọc, giữ lại cho kỳ sau', '500.000 ₫'), findsOneWidget);
      expect(row('Tiền bồi thường', '75.000 ₫'), findsOneWidget);
      expect(row('Số thực nhận', '630.000 ₫'), findsOneWidget);
      expect(find.text('Còn thiếu 75.000 ₫, sẽ thành hóa đơn'), findsOneWidget);
    });

    testWidgets('không có cọc: khoản phải trả thành hóa đơn, không ghi "Trừ"', (tester) async {
      statement['statement'].addAll({
        'depositAmount': 0,
        'refundAmount': 0,
        'damageInvoiceAmount': 75000,
        'overstayDays': 2,
        'overstayAmount': 63000,
        'overstayInvoiceAmount': 63000,
      });
      await open(tester);
      expect(find.textContaining('cọc'), findsNothing);
      expect(find.textContaining('Trừ'), findsNothing);
      expect(row('Hoàn tiền phòng', '630.000 ₫'), findsOneWidget);
      expect(row('Số thực nhận', '630.000 ₫'), findsOneWidget);
      expect(row('Tiền bồi thường', '75.000 ₫'), findsOneWidget);
      expect(row('Tiền ở quá hạn (2 ngày)', '63.000 ₫'), findsOneWidget);
      expect(find.text('Bạn cần trả 138.000 ₫, sẽ thành hóa đơn riêng'), findsOneWidget);
    });

    testWidgets('không có cọc, đã quyết toán: chỉ sang mục Hóa đơn, không đòi trả lại lần nữa', (tester) async {
      final done = server.data['/me/bookings/5/settlement'] = fixture('settlement_final');
      done['finalSettlement'].addAll({'depositAmount': 0, 'refundAmount': 0, 'damageInvoiceAmount': 75000});
      await open(tester);
      expect(find.text('75.000 ₫ đã thành hóa đơn, xem ở mục Hóa đơn'), findsOneWidget);
      expect(find.textContaining('Bạn cần trả'), findsNothing);
    });

    testWidgets('tên màn vừa khung khi chữ to, không mất số phòng', (tester) async {
      tester.platformDispatcher.textScaleFactorTestValue = 1.3;
      addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
      await openApp(tester, server, size: const Size(360, 800), tab: 'Phòng');
      await tapText(tester, 'Xem bảng kê');
      final title = find.descendant(of: find.byType(AppBar), matching: find.text('Trả phòng DOM_B-102'));
      expect(tester.renderObject<RenderParagraph>(title).didExceedMaxLines, isFalse);
      expect(tester.getRect(title).right, lessThanOrEqualTo(360));
    });

    testWidgets('bảng kê cũ không có trường quá hạn', (tester) async {
      for (final key in ['overstayDays', 'overstayAmount', 'overstayInvoiceAmount', 'overstayInvoiceId']) {
        statement['statement'][key] = null;
      }
      await open(tester);
      expect(row('Trừ tiền ở quá hạn', '0 ₫'), findsOneWidget);
      expect(row('Số thực nhận', '1.055.000 ₫'), findsOneWidget);
    });

    testWidgets('đã quyết toán: vào từ "Các lần ở trước", hiện số cuối, không còn nút', (tester) async {
      final done = fixture('settlement_final');
      done['finalSettlement']['refundAmount'] = 400000;
      server.data['/me/bookings/5/settlement'] = done;
      server.data['/me/stays'] = [
        review({'status': 'CHECKED_OUT', 'reviewDueAt': null}),
      ];
      server.data['/me/bookings/5/inspections'] = fixture('records_check_in');
      await openApp(tester, server, tab: 'Phòng');
      await tapText(tester, 'DOM_B-102 / B1');
      expect(find.text('Bảng kê cuối'), findsOneWidget);
      expect(row('Số thực nhận', '1.030.000 ₫'), findsOneWidget);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Khiếu nại'), findsNothing);
      await tapText(tester, 'Xem biên bản');
      expect(find.text('Biên bản nhận phòng'), findsOneWidget);
    });

    testWidgets('không tải được thì báo lỗi, có nút thử lại', (tester) async {
      server.data['/me/bookings/5/settlement'] = null;
      await open(tester);
      expect(find.text('Máy chủ đang bận, hãy thử lại'), findsOneWidget);
      server.data['/me/bookings/5/settlement'] = statement;
      await tapText(tester, 'Thử lại');
      expect(find.text('Số thực nhận'), findsOneWidget);
    });
  });

  group('đồng ý', () {
    testWidgets('hỏi lại, rồi quyết toán ngay', (tester) async {
      await open(tester);
      await tapText(tester, 'Đồng ý');
      await tapText(tester, 'Không');
      expect(server.writes, isEmpty);
      server.onWrite = (_) {
        server.data['/me/stays'] = [
          review({'status': 'CHECKED_OUT', 'reviewDueAt': null}),
        ];
        server.data['/me/bookings/5/settlement'] = fixture('settlement_final');
        return jsonResponse({});
      };
      await tapText(tester, 'Đồng ý');
      await tapText(tester, 'Đồng ý');
      expect(FakeServer.path(server.writes.single), '/me/bookings/5/settlement/accept');
      expect(find.widgetWithText(SnackBar, 'Đã quyết toán'), findsOneWidget);
      expect(find.text('Bảng kê cuối'), findsOneWidget);
      expect(find.text('Đồng ý'), findsNothing);
    });

    testWidgets('bảng kê đổi mà chưa tải lại được: không cho trả lời theo số cũ', (tester) async {
      await open(tester);
      // the manager changed the split meanwhile
      final slow = Completer<Object?>();
      server.data['/me/bookings/5/settlement'] = slow.future;
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(find.text('Đồng ý'), findsNothing);
      slow.complete(null);
      await tester.pumpAndSettle();
      expect(find.text('Máy chủ đang bận, hãy thử lại'), findsOneWidget);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Khiếu nại'), findsNothing);
      statement['statement']['damageAmount'] = 200000;
      server.data['/me/bookings/5/settlement'] = statement;
      await tapText(tester, 'Thử lại');
      expect(row('Trừ bồi thường', '-200.000 ₫'), findsOneWidget);
      expect(enabled(tester, 'Đồng ý'), isTrue);
    });

    testWidgets('bạn cùng phòng vừa khiếu nại (DISPUTE_OPEN): hiện câu của máy chủ, hết nút Đồng ý', (tester) async {
      await open(tester);
      server.onWrite = (_) {
        server.data['/me/stays'] = [
          review({'disputedAt': '2026-11-06T01:00:00Z'}),
        ];
        return jsonResponse({'code': 'DISPUTE_OPEN', 'message': 'Bảng kê đang được khiếu nại'}, 409);
      };
      await tapText(tester, 'Đồng ý');
      await tapText(tester, 'Đồng ý');
      expect(find.text('Bảng kê đang được khiếu nại'), findsOneWidget);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Bạn cùng phòng đang khiếu nại, chờ quản lý quyết định'), findsOneWidget);
    });

    testWidgets('mất mạng: không gửi lại, hết nút tới khi tải lại được', (tester) async {
      await open(tester);
      server.onWrite = (_) {
        server.down = true;
        throw http.ClientException('reset');
      };
      await tapText(tester, 'Đồng ý');
      await tapText(tester, 'Đồng ý');
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Khiếu nại'), findsNothing);
      server.down = false;
      await tapText(tester, 'Thử lại');
      expect(enabled(tester, 'Đồng ý'), isTrue);
      expect(server.writes, hasLength(1));
    });
  });

  group('khiếu nại', () {
    // R5: TC-039
    testWidgets('19 ký tự thì chưa gửi được, 20 thì được; đếm như máy chủ', (tester) async {
      await open(tester);
      await tapText(tester, 'Khiếu nại');
      expect(find.text('• Bảng kê trả phòng của bạn'), findsOneWidget);
      for (final (text, count, ok) in [
        ('   ${'x' * 19}   ', 19, false),
        ('  ${'x' * 20}  ', 20, true),
        ('😀' * 9, 18, false), // one emoji is two of the server's characters
        ('😀' * 10, 20, true),
        ('x' * 2000, 2000, true),
        ('x' * 2001, 2001, false),
      ]) {
        await write(tester, text);
        expect(find.text('$count ký tự (ít nhất 20, nhiều nhất 2.000)'), findsOneWidget);
        expect(enabled(tester, 'Gửi khiếu nại'), ok, reason: '$count');
      }
    });

    testWidgets('gửi lý do đã cắt khoảng trắng; xong thì ẩn hai nút', (tester) async {
      await open(tester);
      await tapText(tester, 'Khiếu nại');
      await write(tester, '  $_reason ');
      server.onWrite = (_) {
        server.data['/me/stays'] = [
          review({'disputedAt': '2026-11-06T01:00:00Z', 'disputed': true}),
        ];
        return jsonResponse([], 201);
      };
      await tapText(tester, 'Gửi khiếu nại');
      expect(FakeServer.path(server.writes.single), '/me/bookings/5/settlement/dispute');
      expect(body(server.writes.single), {'reason': _reason});
      expect(find.text('Đã gửi khiếu nại'), findsOneWidget);
      expect(find.text('Đang khiếu nại, chờ quản lý quyết định'), findsOneWidget);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Khiếu nại'), findsNothing);
    });

    for (final (code, message) in [
      ('DISPUTE_CLOSED', 'Đã hết hạn khiếu nại bảng kê này'),
      ('DISPUTE_ALREADY_OPEN', 'Bạn đã khiếu nại bảng kê này'),
    ]) {
      testWidgets('máy chủ từ chối: $code, chữ đã gõ còn nguyên', (tester) async {
        await open(tester);
        await tapText(tester, 'Khiếu nại');
        await write(tester, _reason);
        server.onWrite = (_) => jsonResponse({'code': code, 'message': message}, 409);
        await tapText(tester, 'Gửi khiếu nại');
        expect(find.text(message), findsOneWidget);
        expect(find.text(_reason), findsOneWidget);
      });
    }

    testWidgets('mất mạng: giữ chữ, tải lại mới cho gửi tiếp', (tester) async {
      await open(tester);
      await tapText(tester, 'Khiếu nại');
      await write(tester, _reason);
      server.onWrite = (_) {
        server.down = true;
        throw http.ClientException('reset');
      };
      await tapText(tester, 'Gửi khiếu nại');
      expect(enabled(tester, 'Gửi khiếu nại'), isFalse);
      server
        ..down = false
        ..data['/me/stays'] = [
          review({'disputedAt': '2026-11-06T01:00:00Z', 'disputed': true}), // it had arrived
        ];
      await tapText(tester, 'Thử lại');
      expect(find.text(_reason), findsOneWidget);
      expect(find.text('Không còn khoản nào để khiếu nại'), findsOneWidget);
      expect(enabled(tester, 'Gửi khiếu nại'), isFalse);
      expect(server.writes, hasLength(1));
    });

    testWidgets('chỉ bạn cùng phòng khiếu nại: không nói là mình, vẫn khiếu nại được', (tester) async {
      server.data['/me/stays'] = [
        review({'disputedAt': '2026-11-05T01:00:00Z'}),
      ];
      await openApp(tester, server, tab: 'Phòng');
      const theirs = 'Bạn cùng phòng đang khiếu nại, chờ quản lý quyết định';
      const mine = 'Đang khiếu nại, chờ quản lý quyết định';
      expect(find.text(theirs), findsOneWidget);
      expect(find.text(mine), findsNothing);
      await tapText(tester, 'Xem bảng kê');
      expect(find.text(theirs), findsOneWidget);
      expect(find.text(mine), findsNothing);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.textContaining('tự quyết toán'), findsNothing); // the deadline settles nothing now
      expect(enabled(tester, 'Khiếu nại'), isTrue);
    });

    testWidgets('hết hạn trong lúc đang mở màn: tải lại, hết hai nút', (tester) async {
      server.data['/me/stays'] = [
        review({'reviewDueAt': '2026-11-06T01:03:00Z'}),
      ];
      await open(tester);
      expect(enabled(tester, 'Đồng ý'), isTrue);
      final reads = server.reads('/me/stays');
      server.data['/me/registration']['now'] = '2026-11-06T01:03:30Z';
      await tester.pump(const Duration(minutes: 3));
      await tester.pumpAndSettle();
      expect(server.reads('/me/stays'), reads + 1);
      expect(find.text('Đồng ý'), findsNothing);
      expect(find.text('Khiếu nại'), findsNothing);
      expect(find.text('Đã hết hạn trả lời, hệ thống đang quyết toán'), findsOneWidget);
    });
  });

  group('bồi thường đồ dùng chung', () {
    testWidgets('tên, tổng, phần của mình, hạn; khiếu nại qua đơn của mình', (tester) async {
      server.data['/me/stays'] = [roommate()];
      await openApp(tester, server, tab: 'Phòng');
      expect(find.text('Bồi thường đồ dùng chung'), findsOneWidget);
      expect(find.text('Đèn trần'), findsOneWidget);
      expect(row('Tổng tiền', '300.000 ₫'), findsOneWidget);
      expect(row('Phần của bạn', '75.000 ₫'), findsOneWidget);
      expect(find.text('Khiếu nại trước 07/11/2026 08:00'), findsOneWidget);
      expect(find.textContaining('Không cần bấm đồng ý'), findsOneWidget);
      await tapText(tester, 'Khiếu nại');
      expect(find.textContaining('mọi khoản đang chờ của bạn'), findsOneWidget);
      expect(find.text('• Đèn trần, phần của bạn 75.000 ₫'), findsOneWidget);
      expect(find.text('• Bảng kê trả phòng của bạn'), findsNothing);
      await write(tester, _reason);
      server.onWrite = (_) {
        server.data['/me/stays'] = [
          roommate({'disputed': true}),
        ];
        return jsonResponse([], 201);
      };
      await tapText(tester, 'Gửi khiếu nại');
      expect(FakeServer.path(server.writes.single), '/me/bookings/6/settlement/dispute');
      expect(find.text('Đang khiếu nại, chờ quản lý quyết định'), findsOneWidget);
      expect(find.text('Khiếu nại'), findsNothing);
    });

    testWidgets('quá hạn thì không còn nút', (tester) async {
      server.data['/me/stays'] = [
        roommate({'dueAt': '2026-11-06T00:00:00Z'}),
      ];
      await openApp(tester, server, tab: 'Phòng');
      expect(find.text('Đã hết hạn khiếu nại'), findsOneWidget);
      expect(find.text('Khiếu nại'), findsNothing);
    });

    testWidgets('đã trả phòng xong mà còn khoản của người khác thì vẫn thấy', (tester) async {
      server.data['/me/stays'] = [
        {...roommate(), 'status': 'CHECKED_OUT'},
      ];
      await openApp(tester, server, tab: 'Phòng');
      expect(find.text('Đèn trần'), findsOneWidget);
      expect(enabled(tester, 'Khiếu nại'), isTrue);
    });
  });

  testWidgets('rộng 360, cỡ chữ 1,3 không tràn', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    server.data['/me/stays'] = [
      review({'sharedDamages': roommate()['sharedDamages']}),
    ];
    statement['statement'].addAll({'overstayDays': 12, 'overstayAmount': 1063000, 'damageInvoiceAmount': 8100000});
    await openApp(tester, server, size: const Size(360, 640), tab: 'Phòng');
    await tapText(tester, 'Xem bảng kê');
    await tapText(tester, 'Khiếu nại');
    expect(find.text('• Bảng kê trả phòng của bạn'), findsOneWidget);
    expect(find.text('• Đèn trần, phần của bạn 75.000 ₫'), findsOneWidget);
  });
}
