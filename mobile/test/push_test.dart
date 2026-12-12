import 'dart:async';
import 'dart:convert';

import 'package:app/push.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

class _FakePush implements Push {
  final calls = <String>[];
  final messages = StreamController<void>.broadcast();
  final taps = StreamController<void>.broadcast();
  final renewals = StreamController<void>.broadcast();
  bool broken = false;
  bool tapped = false;

  /// Holds [forget] until completed.
  Completer<void>? slow;
  var _token = 1;

  @override
  Stream<void> get received => messages.stream;
  @override
  Stream<void> get opened => taps.stream;
  @override
  Stream<void> get renewed => renewals.stream;

  @override
  Future<void> ask() async {
    calls.add('ask');
    if (broken) throw StateError('từ chối');
  }

  @override
  Future<bool> openedApp() async => tapped;

  @override
  Future<String?> token() async {
    calls.add('token');
    if (broken) throw StateError('không có Google Play');
    return 'phone-$_token';
  }

  @override
  Future<void> forget() async {
    calls.add('forget');
    await slow?.future;
    if (broken) throw StateError('mất mạng');
    _token++;
  }

  @override
  Future<void> clearTray() async => calls.add('clearTray');
}

void main() {
  late FakeServer server;
  late _FakePush push;

  setUp(() {
    server = FakeServer();
    push = _FakePush();
  });

  List<String> registered() => [
    for (final r in server.writes)
      if (FakeServer.path(r) == '/me/devices') jsonDecode(r.body)['token'],
  ];

  Future<void> leaveAndReturn(WidgetTester tester) async {
    for (final s in [
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]) {
      tester.binding.handleAppLifecycleStateChanged(s);
    }
    await tester.pumpAndSettle();
  }

  Future<void> logout(WidgetTester tester) async {
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Đăng xuất');
  }

  Future<void> login(WidgetTester tester) async {
    server.onWrite = (r) =>
        jsonResponse(FakeServer.path(r) == '/auth/otp/verify' ? {'accessToken': 'tok2', 'expiresAt': 'x'} : {});
    await tester.enterText(find.byType(EditableText), 'SE180999');
    await tapText(tester, 'Gửi mã');
    await tester.enterText(find.byType(EditableText), '123456');
    await tapText(tester, 'Đăng nhập');
  }

  testWidgets('đã đăng nhập: xin quyền một lần, gửi token khi mở app, khi quay lại và khi token đổi', (tester) async {
    await openApp(tester, server, push: push);
    expect(push.calls.where((c) => c == 'ask'), hasLength(1));
    expect(registered(), ['phone-1']);
    expect(server.writes.single.method, 'PUT');
    expect(server.writes.single.headers['Authorization'], 'Bearer tok');
    await leaveAndReturn(tester);
    expect(registered(), hasLength(2));
    push._token = 7;
    push.renewals.add(null);
    await tester.pumpAndSettle();
    expect(registered().last, 'phone-7');
    expect(push.calls.where((c) => c == 'ask'), hasLength(1));
    expect(push.calls, isNot(contains('forget')));
    expect(push.calls, isNot(contains('clearTray')));
  });

  testWidgets('từ chối quyền, máy không có Google Play: app vẫn chạy', (tester) async {
    push.broken = true;
    await openApp(tester, server, push: push);
    expect(registered(), isEmpty);
    expect(find.byTooltip('Thông báo'), findsOneWidget);
  });

  testWidgets('đăng xuất thì hủy token; người sau dùng token mới, kể cả khi đăng nhập lúc đang hủy', (tester) async {
    await openApp(tester, server, push: push);
    push.slow = Completer();
    await logout(tester);
    expect(push.calls.last, 'forget');
    await login(tester);
    expect(registered(), ['phone-1']);
    push.slow!.complete();
    await tester.pumpAndSettle();
    // Sau khi hủy token, để không còn thông báo nào tới thêm; và trước khi người sau nhận token.
    expect(push.calls.where((c) => c != 'ask'), ['token', 'forget', 'clearTray', 'token']);
    expect(registered(), ['phone-1', 'phone-2']);
    expect(server.writes.last.headers['Authorization'], 'Bearer tok2');
  });

  testWidgets('hết phiên cũng hủy; mất mạng thì hủy lại khi mở app ở màn đăng nhập', (tester) async {
    await openApp(tester, server, push: push);
    push.broken = true;
    server.data['/me/registration'] = jsonResponse({'code': 'UNAUTHORIZED', 'message': 'x'}, 401);
    await leaveAndReturn(tester);
    expect(find.text('Phiên đăng nhập đã hết'), findsOneWidget);
    final before = push.calls.where((c) => c == 'forget').length;
    expect(before, greaterThan(0));
    expect(push.calls.last, 'clearTray', reason: 'mất mạng vẫn xóa thông báo của người cũ khỏi máy');
    push.broken = false;
    await leaveAndReturn(tester);
    expect(push.calls.where((c) => c == 'forget'), hasLength(before + 1));
  });

  testWidgets('đang mở app: có thông báo thì số trên chuông đổi ngay, không mở màn hình nào', (tester) async {
    await openApp(tester, server, push: push);
    server.data['/me/notifications'] = fixture('notifications');
    push.messages.add(null);
    await tester.pumpAndSettle();
    expect(find.text('CampusStay'), findsOneWidget);
    expect(server.reads('/me/notifications'), 2);
  });

  testWidgets('chạm thông báo mở danh sách, chạm nữa không mở chồng', (tester) async {
    await openApp(tester, server, push: push);
    push.taps.add(null);
    await tester.pumpAndSettle();
    push.taps.add(null);
    await tester.pumpAndSettle();
    expect(find.text('Chưa có thông báo nào'), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('CampusStay'), findsOneWidget);
    push.taps.add(null);
    await tester.pumpAndSettle();
    expect(find.text('Chưa có thông báo nào'), findsOneWidget);
  });

  testWidgets('chạm thông báo khi app đã tắt cũng mở danh sách', (tester) async {
    push.tapped = true;
    await openApp(tester, server, push: push);
    expect(find.text('Chưa có thông báo nào'), findsOneWidget);
  });
}
