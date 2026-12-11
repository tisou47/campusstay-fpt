import 'dart:convert';
import 'dart:io';

import 'package:app/format.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// A real answer of the backend, recorded with the `demo` profile. Fresh copy each time: tests change it.
dynamic fixture(String name) => jsonDecode(File('test/fixtures/$name.json').readAsStringSync());

http.Response jsonResponse(Object? body, [int status = 200]) =>
    http.Response.bytes(utf8.encode(jsonEncode(body)), status);

class MemoryStorage extends Fake implements FlutterSecureStorage {
  MemoryStorage([this.value]);

  String? value;
  bool broken = false;

  @override
  dynamic noSuchMethod(Invocation i) {
    if (broken) return i.memberName == #read ? Future<String?>.error('hỏng') : Future<void>.error('hỏng');
    switch (i.memberName) {
      case #read:
        return Future<String?>.value(value);
      case #write:
        value = i.namedArguments[#value] as String?;
        return Future<void>.value();
      case #delete:
        value = null;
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
      '/me/survey': fixture('survey_done'),
      '/me/profile': fixture('profile'),
      '/clock': fixture('clock'),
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
    if (answer is http.Response) return answer;
    return answer == null ? http.Response('<html>', 502) : jsonResponse(answer);
  });
}

/// Countdowns follow the test's fake time.
void useFakeStopwatch(WidgetTester tester) {
  newStopwatch = tester.binding.clock.stopwatch;
  addTearDown(() => newStopwatch = Stopwatch.new);
}
