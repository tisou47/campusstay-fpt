import 'dart:async';
import 'dart:typed_data';

import 'package:app/api_client.dart';
import 'package:app/record_draft.dart';
import 'package:app/student_store.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import 'support.dart';

void main() {
  late FakeServer server;
  late int lost;
  const second = Duration(seconds: 1);

  Future<StudentStore> open(WidgetTester tester) async {
    lost = 0;
    final store = StudentStore(
      ApiClient(server.client, base: 'https://x.test', token: () => 'tok', onSessionLost: () => lost++),
      DraftBox(MemoryStorage()),
    );
    await tester.pump();
    return store;
  }

  void background(WidgetTester tester) {
    for (final s in [AppLifecycleState.inactive, AppLifecycleState.hidden, AppLifecycleState.paused]) {
      tester.binding.handleAppLifecycleStateChanged(s);
    }
  }

  void foreground(WidgetTester tester) {
    for (final s in [AppLifecycleState.hidden, AppLifecycleState.inactive, AppLifecycleState.resumed]) {
      tester.binding.handleAppLifecycleStateChanged(s);
    }
  }

  setUp(() => server = FakeServer());

  testWidgets('tạo ra là tải đủ dữ liệu', (tester) async {
    final store = await open(tester);
    expect(store.registration!.phase, 'REGISTRATION');
    expect(store.invoices, isEmpty);
    expect((store.room!.status, store.profile!.studentCode), ('NONE', 'AI180001'));
    expect(store.survey!.answers['NOISE'], 4);
    expect(store.clock!.demo, isTrue);
    expect(store.error, isNull);
    store.dispose();
  });

  testWidgets('không chờ thanh toán thì không hỏi lại', (tester) async {
    final store = await open(tester);
    final before = server.requests.length;
    await tester.pump(second * 30);
    expect(server.requests, hasLength(before));
    store.dispose();
  });

  testWidgets('chờ thanh toán thì hỏi mỗi 5 giây; trả xong thì ngừng và tải lại cả phòng', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    final store = await open(tester);
    expect(server.reads('/me/registration'), 1);
    await tester.pump(second * 4);
    expect(server.reads('/me/registration'), 1);
    await tester.pump(second);
    expect((server.reads('/me/registration'), server.reads('/me/invoices'), server.reads('/me/room')), (2, 2, 1));

    server.data['/me/registration'] = fixture('registration_waiting');
    server.data['/me/room'] = fixture('room_waiting');
    await tester.pump(second * 5);
    await tester.pump();
    expect(store.registration!.current!.status, 'PAID_WAITING_ALLOCATION');
    expect(store.room!.status, 'WAITING');
    final after = server.requests.length;
    await tester.pump(second * 20);
    expect(server.requests, hasLength(after));
    store.dispose();
  });

  testWidgets('app vào nền thì ngừng hỏi, mở lại thì tải ngay rồi hỏi tiếp', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    final store = await open(tester);
    background(tester);
    await tester.pump(second * 30);
    expect(server.reads('/me/registration'), 1);
    foreground(tester);
    await tester.pump();
    expect((server.reads('/me/registration'), server.reads('/me/room')), (2, 2));
    await tester.pump(second * 5);
    expect(server.reads('/me/registration'), 3);
    store.dispose();
  });

  testWidgets('đang tải dở mà vào nền thì cũng không hẹn hỏi tiếp', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    final store = await open(tester);
    final refreshing = store.refreshPayment();
    background(tester);
    await refreshing;
    await tester.pump(second * 30);
    expect(server.reads('/me/registration'), 2);
    foreground(tester);
    store.dispose();
  });

  testWidgets('kéo thanh thông báo xuống (inactive) không tính là rời app', (tester) async {
    final store = await open(tester);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pump();
    expect(server.reads('/me/registration'), 1);
    store.dispose();
  });

  testWidgets('đang xem hóa đơn còn nợ thì hỏi lại, đóng thì thôi', (tester) async {
    server.data['/me/invoices'] = fixture('invoices_utility');
    final store = await open(tester);
    store.watchInvoice(store.invoices!.single.id);
    await tester.pump(second * 5);
    expect(server.reads('/me/invoices'), 2);
    store.unwatchInvoice();
    await tester.pump(second * 20);
    expect(server.reads('/me/invoices'), 2);

    server.data['/me/invoices'] = fixture('invoices_paid');
    await store.refreshAll();
    store.watchInvoice(store.invoices!.single.id);
    await tester.pump(second * 20);
    expect(server.reads('/me/invoices'), 3);
    store.dispose();
  });

  testWidgets('lệnh ghi gửi đúng nội dung rồi tải lại', (tester) async {
    final store = await open(tester);
    server.onWrite = (_) {
      server.data['/me/registration'] = fixture('registration_pending_group');
      return jsonResponse({}, 201);
    };
    expect(await store.hold(2, {'create': true}), isTrue);
    expect(FakeServer.path(server.writes.single), '/me/applications');
    expect(server.writes.single.body, '{"type":"NEW","termId":2,"roomTypeId":2,"group":{"create":true}}');
    expect(store.registration!.current!.status, 'PENDING_PAYMENT');
    expect(store.busy, isFalse);

    await store.cancel(46);
    await store.joinGroup(46, {'code': 'ABCDEF'});
    await store.leaveGroup(46);
    await store.saveSurvey({'NOISE': 3});
    await store.renew();
    expect(server.writes.skip(1).map((r) => '${r.method} ${FakeServer.path(r)} ${r.body}'), [
      'POST /me/applications/46/cancel ',
      'POST /me/applications/46/group {"code":"ABCDEF"}',
      'DELETE /me/applications/46/group ',
      'PUT /me/survey {"answers":{"NOISE":3}}',
      'POST /me/applications {"type":"RENEWAL","termId":2}',
    ]);
    store.dispose();
  });

  testWidgets('nhận phòng, biên bản, trả phòng gửi đúng đường và đúng thân', (tester) async {
    final store = await open(tester);
    final draft = RecordDraft(34, 'CHECK_IN')
      ..item('BED').condition = 'OK'
      ..overview.add('p1');
    await store.checkIn(34);
    await store.submitCheckIn(34, draft);
    await store.checkOut(34, draft);
    const record = '"items":[{"code":"BED","condition":"OK"}],"overviewPhotoIds":["p1"]';
    expect(server.writes.map((r) => '${r.method} ${FakeServer.path(r)} ${r.body}'), [
      'POST /me/bookings/34/check-in ',
      'POST /me/bookings/34/inspections {"kind":"CHECK_IN",$record}',
      'POST /me/bookings/34/check-out {$record}',
    ]);
    store.dispose();
  });

  testWidgets('gọi riêng: mã cửa, danh mục, biên bản, mã chụp, ảnh; không tải lại cả store', (tester) async {
    server.data['/me/door-code'] = {'code': '2580', 'message': null};
    server.data['/me/bookings/34/inspections'] = fixture('records_check_in');
    server.data['/files/p1'] = http.Response.bytes([1, 2], 200);
    final store = await open(tester);
    final before = server.reads('/me/stays');
    expect((await store.doorCode()).code, '2580');
    expect((await store.catalog(34)).items, hasLength(17));
    expect(server.requests.last.url.query, 'bookingId=34');
    expect((await store.records(34)).single.kind, 'CHECK_IN');
    expect(await store.photo('p1'), [1, 2]);
    server.onWrite = (_) => jsonResponse({'token': 'abc', 'expiresAt': '2026-11-03T01:05:00Z'}, 201);
    final token = await store.captureToken(34, 'CHECK_IN');
    expect((token.token, token.expiresAt), ('abc', DateTime.utc(2026, 11, 3, 1, 5)));
    expect(server.writes.last.body, '{"bookingId":34,"recordKind":"CHECK_IN"}');
    server.onWrite = (_) => jsonResponse({'id': 'p2'}, 201);
    expect(await store.uploadPhoto((bytes: Uint8List(3), sha256: 'ff'), 'abc'), 'p2');
    expect(server.reads('/me/stays'), before);
    store.dispose();
  });

  testWidgets('đọc tin: chỉ tải lại bảng tin, số chưa đọc giảm', (tester) async {
    final post = {
      'id': 5, 'category': 'RULES', 'title': 'Giờ đóng cổng', 'body': '23 giờ', 'pinned': false, 'read': false, //
      'createdAt': '2026-11-02T14:15:00Z',
    };
    server.data['/me/announcements'] = [post];
    server.data['/me/notifications'] = fixture('notifications');
    final store = await open(tester);
    expect(store.unread, 2);
    server.onWrite = (r) {
      server.data['/me/announcements'][0]['read'] = true;
      return http.Response('', 204);
    };
    final before = server.requests.length;
    await store.readAnnouncement(5);
    expect(FakeServer.path(server.writes.single), '/me/announcements/5/read');
    expect(server.requests.length, before + 2);
    expect(store.unread, 1);
    store.dispose();
  });

  testWidgets('đọc thông báo: chỉ tải lại thông báo', (tester) async {
    server.data['/me/notifications'] = fixture('notifications');
    final store = await open(tester);
    expect(store.notifications!.single.read, isFalse);
    server.onWrite = (_) {
      server.data['/me/notifications'][0]['read'] = true;
      return http.Response('', 204);
    };
    await store.markRead(31);
    expect(FakeServer.path(server.writes.single), '/me/notifications/31/read');
    expect(store.notifications!.single.read, isTrue);
    expect(server.reads('/me/stays'), 1);
    store.dispose();
  });

  testWidgets('vẫn mất mạng sau khi nhận phòng thì không giữ đơn ở cũ', (tester) async {
    server.data['/me/stays'] = fixture('stays_assigned');
    final store = await open(tester);
    expect(store.stays!.single.status, 'ASSIGNED');
    server.down = true;
    await expectLater(store.checkIn(34), throwsA(isA<ApiException>()));
    expect(store.stays, isNull);
    store.dispose();
  });

  testWidgets('lệnh ghi mất mạng: không gửi lại, tải lại trạng thái và thấy đơn đã tạo', (tester) async {
    final store = await open(tester);
    server.onWrite = (_) {
      server.data['/me/registration'] = fixture('registration_pending_group'); // the server did get it
      throw http.ClientException('reset');
    };
    await expectLater(store.hold(2, null), throwsA(isA<ApiException>().having((e) => e.code, 'code', 'NETWORK')));
    expect(server.writes, hasLength(1));
    expect(store.registration!.current, isNotNull);
    expect(store.busy, isFalse);
    store.dispose();
  });

  testWidgets('vẫn mất mạng sau lệnh ghi thì không cho bấm tiếp trên dữ liệu cũ', (tester) async {
    final store = await open(tester);
    server.down = true;
    await expectLater(store.hold(2, null), throwsA(isA<ApiException>()));
    expect(store.registration, isNull);
    expect(store.error!.message, 'Không kết nối được máy chủ');
    server.down = false;
    await store.refreshAll();
    expect(store.registration, isNotNull);
    expect(store.error, isNull);
    store.dispose();
  });

  testWidgets('đang gửi thì lệnh thứ hai bị bỏ qua', (tester) async {
    final store = await open(tester);
    final first = store.hold(2, null);
    expect(store.busy, isTrue);
    expect(await store.hold(2, null), isFalse);
    expect(await first, isTrue);
    expect(server.writes, hasLength(1));
    store.dispose();
  });

  testWidgets('phản hồi cũ về muộn không đè dữ liệu mới', (tester) async {
    final store = await open(tester);
    final slow = Completer<Object>();
    server.data['/me/registration'] = slow.future;
    final old = store.refreshPayment(); // asked before the hold exists
    await tester.pump();
    server.data['/me/registration'] = fixture('registration_pending_group');
    await store.refreshAll();
    slow.complete(fixture('registration_open'));
    await old;
    expect(store.registration!.current, isNotNull);
    store.dispose();
  });

  testWidgets('một phần lỗi vẫn giữ phần tải được, nội dung lạ không làm hỏng app', (tester) async {
    server.data['/me/room'] = {'unexpected': true};
    final store = await open(tester);
    expect(store.registration, isNotNull);
    expect(store.room, isNull);
    expect(store.error!.message, 'Máy chủ đang bận, hãy thử lại');
    store.dispose();
  });

  testWidgets('đăng xuất (dispose) thì ngừng hỏi, phản hồi về muộn không lỗi', (tester) async {
    server.data['/me/registration'] = fixture('registration_pending_group');
    final store = await open(tester);
    final refreshing = store.refreshAll();
    store.dispose();
    await refreshing;
    final before = server.requests.length;
    await tester.pump(second * 30);
    expect(server.requests, hasLength(before));
  });
}
