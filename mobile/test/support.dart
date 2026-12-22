import 'dart:convert';
import 'dart:io';

import 'package:app/boot_clock.dart';
import 'package:app/format.dart';
import 'package:app/main.dart';
import 'package:app/push.dart';
import 'package:app/session.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

/// A real answer of the backend, recorded with the `demo` profile. Fresh copy each time: tests change it.
dynamic fixture(String name) => jsonDecode(File('test/fixtures/$name.json').readAsStringSync());

/// The recorded stay (Fall2026, living in DOM_A-101 / B2) with [changes].
Map<String, dynamic> stay([Map<String, Object?> changes = const {}]) => {...fixture('stays_checked_in')[0], ...changes};

/// The recorded stay of the next term (Spring2027, DOM_A-303 / B2, not yet its day) with [changes].
Map<String, dynamic> nextStay([Map<String, Object?> changes = const {}]) => {
  ...fixture('stays_assigned')[0],
  ...changes,
};

http.Response jsonResponse(Object? body, [int status = 200]) =>
    http.Response.bytes(utf8.encode(jsonEncode(body)), status);

class MemoryStorage extends Fake implements FlutterSecureStorage {
  MemoryStorage([String? token]) : values = {'token': ?token};

  final Map<String, String> values;
  bool broken = false;

  @override
  dynamic noSuchMethod(Invocation i) {
    if (broken) return i.memberName == #read ? Future<String?>.error('hỏng') : Future<void>.error('hỏng');
    final key = i.namedArguments[#key] as String;
    switch (i.memberName) {
      case #read:
        return Future<String?>.value(values[key]);
      case #write:
        values[key] = i.namedArguments[#value] as String;
        return Future<void>.value();
      case #delete:
        values.remove(key);
        return Future<void>.value();
    }
    return super.noSuchMethod(i);
  }
}

/// Answers GETs from [data]; [onWrite] answers everything else. [down] = no network.
class FakeServer {
  FakeServer() {
    data = {
      '/me/registration': fixture('registration_open'),
      '/me/invoices': fixture('invoices_empty'),
      '/me/room': fixture('room_none'),
      '/me/stays': [],
      '/me/refund-account': http.Response('', 204),
      '/me/refunds': [],
      '/me/announcements': [],
      '/me/notifications': [],
      '/me/inspection-items': fixture('catalog'),
      '/me/survey': fixture('survey_done'),
      '/me/profile': fixture('profile'),
      '/me/credit': fixture('credit'),
      '/clock': fixture('clock'),
      // An older server: no privacy API. Tests of the new one set their own answer.
      '/me/privacy': jsonResponse({'code': 'NOT_FOUND', 'message': 'Không tìm thấy'}, 404),
      '/me/family-days': jsonResponse({'code': 'NOT_FOUND', 'message': 'Không tìm thấy'}, 404),
    };
  }

  late Map<String, dynamic> data;
  bool down = false;
  http.Response Function(http.Request)? onWrite;
  final requests = <http.Request>[];

  Iterable<http.Request> get writes => requests.where((r) => r.method != 'GET');

  static String path(http.Request r) => r.url.path.replaceFirst('/api/v1', '');

  int reads(String p) => requests.where((r) => r.method == 'GET' && path(r) == p).length;

  late final client = MockClient((r) async {
    requests.add(r);
    if (down) throw const SocketException('down');
    if (r.method != 'GET') return onWrite?.call(r) ?? jsonResponse({});
    final answer = await data[path(r)]; // may be a Future, for a slow answer
    // One business clock: the recordings were made days apart.
    if (path(r) == '/clock' && data['/me/registration'] is Map) {
      return jsonResponse({...answer as Map, 'now': data['/me/registration']['now']});
    }
    if (answer is http.Response) return answer;
    return answer == null ? http.Response('<html>', 502) : jsonResponse(answer);
  });
}

/// How long the phone slept: the boot clock counts it, timers do not.
Duration slept = Duration.zero;

/// Countdowns follow the test's fake time.
void useFakeStopwatch(WidgetTester tester) {
  startTimer = () {
    final watch = tester.binding.clock.stopwatch()..start();
    return () => watch.elapsed + slept;
  };
  slept = Duration.zero;
  addTearDown(() => startTimer = startBootTimer);
}

/// The whole app, already logged in, on a phone-sized screen.
Future<void> openApp(
  WidgetTester tester,
  FakeServer server, {
  Size size = const Size(400, 800),
  String? tab,
  MemoryStorage? storage,
  Push? push,
}) async {
  useFakeStopwatch(tester);
  tester.view
    ..physicalSize = size
    ..devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final session = Session(storage: storage ?? MemoryStorage('tok'), client: server.client, base: 'https://x.test');
  await session.load();
  if (push != null) addTearDown(PushRegistration(push, session).dispose);
  await tester.pumpWidget(CampusStayApp(session: session, push: push));
  await tester.pumpAndSettle();
  if (tab != null) await openTab(tester, tab);
}

Future<void> openTab(WidgetTester tester, String label) async {
  await tester.tap(find.descendant(of: find.byType(NavigationBar), matching: find.text(label)));
  await tester.pumpAndSettle();
}

Future<void> tapText(WidgetTester tester, String text) async {
  await tester.ensureVisible(find.text(text).last);
  await tester.pumpAndSettle();
  await tester.tap(find.text(text).last);
  await tester.pumpAndSettle();
}

/// Whether the button carrying [text] can be pressed.
bool enabled(WidgetTester tester, String text) => tester
    .widget<ButtonStyleButton>(find.ancestor(of: find.text(text), matching: find.bySubtype<ButtonStyleButton>()).first)
    .enabled;
