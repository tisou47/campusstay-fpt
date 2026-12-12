import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:app/api_client.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

const _html = '<html><body>nginx</body></html>';

void main() {
  late int lost;
  late List<http.Request> sent;
  setUp(() {
    lost = 0;
    sent = [];
  });

  ApiClient client(Future<http.Response> Function(http.Request) answer, {String? token = 'tok'}) => ApiClient(
    MockClient((r) {
      sent.add(r);
      return answer(r);
    }),
    base: 'https://x.test',
    token: () => token,
    onSessionLost: () => lost++,
  );

  http.Response json(int status, String body) => http.Response.bytes(utf8.encode(body), status);

  Future<ApiException> failure(Future<Object?> call) async {
    try {
      await call;
    } on ApiException catch (e) {
      return e;
    }
    throw TestFailure('không ném ApiException');
  }

  test('gửi token, đọc tiếng Việt đúng khi Content-Type không ghi charset', () async {
    final api = client((_) async => json(200, '{"name":"Nguyễn Văn Ấn"}'));
    expect(await api.get('/me/profile'), {'name': 'Nguyễn Văn Ấn'});
    expect(sent.single.url.toString(), 'https://x.test/api/v1/me/profile');
    expect(sent.single.headers['Authorization'], 'Bearer tok');
  });

  test('gửi thân JSON, 204 trả null', () async {
    final api = client((_) async => http.Response('', 204));
    expect(await api.send('POST', '/me/x', {'a': 'ộ'}), isNull);
    expect(sent.single.headers['Content-Type'], startsWith('application/json'));
    expect(jsonDecode(utf8.decode(sent.single.bodyBytes)), {'a': 'ộ'});
  });

  test('chưa đăng nhập thì không gửi Authorization', () async {
    await client((_) async => json(200, '{}'), token: null).get('/x');
    expect(sent.single.headers.containsKey('Authorization'), isFalse);
  });

  test('ApiError: giữ nguyên câu của backend', () async {
    final e = await failure(
      client((_) async => json(409, '{"code":"QUOTA_EXHAUSTED","message":"Loại phòng này đã hết suất"}'))
          .send('POST', '/me/applications', {}),
    );
    expect((e.status, e.code, e.message), (409, 'QUOTA_EXHAUSTED', 'Loại phòng này đã hết suất'));
    expect(lost, 0);
  });

  test('401 khi đang dùng thì báo mất phiên', () async {
    final e = await failure(
      client((_) async => json(401, '{"code":"UNAUTHORIZED","message":"Chưa đăng nhập"}')).get('/me/room'),
    );
    expect(e.status, 401);
    expect(lost, 1);
  });

  test('401 của phiên cũ không làm mất phiên mới', () async {
    String token = 'old';
    final api = ApiClient(
      MockClient((_) async {
        token = 'new';
        return json(401, '{}');
      }),
      base: 'https://x.test',
      token: () => token,
      onSessionLost: () => lost++,
    );
    await failure(api.get('/me/room'));
    expect(lost, 0);
  });

  test('401 khi nhập mã OTP chỉ là sai mã', () async {
    final e = await failure(
      client(
        (_) async => json(401, '{"code":"INVALID_OTP","message":"Mã đăng nhập không đúng hoặc đã hết hạn"}'),
        token: null,
      ).send('POST', '/auth/otp/verify', {}),
    );
    expect(e.message, 'Mã đăng nhập không đúng hoặc đã hết hạn');
    expect(lost, 0);
  });

  test('429 HTML của nginx', () async {
    final e = await failure(client((_) async => http.Response(_html, 429)).get('/x'));
    expect(e.message, 'Bạn thao tác quá nhanh, hãy thử lại sau một phút');
    expect(e.status, 429);
  });

  test('502 HTML, 200 không phải JSON, lỗi Spring không có code', () async {
    for (final r in [
      http.Response(_html, 502),
      http.Response(_html, 200),
      json(500, '{"timestamp":"x","status":500,"error":"Internal Server Error"}'),
      http.Response.bytes([0xff, 0xfe], 200),
    ]) {
      final e = await failure(client((_) async => r).get('/x'));
      expect(e.message, 'Máy chủ đang bận, hãy thử lại');
      expect(e.status, r.statusCode);
    }
  });

  test('mất mạng: code NETWORK, lệnh ghi chỉ gửi một lần', () async {
    for (final error in [
      const SocketException('down'),
      http.ClientException('reset'),
      const HandshakeException('tls'),
    ]) {
      sent.clear();
      final e = await failure(client((_) async => throw error).send('POST', '/me/applications', {}));
      expect((e.status, e.code, e.message), (null, 'NETWORK', 'Không kết nối được máy chủ'));
      expect(sent, hasLength(1));
    }
  });

  testWidgets('quá 15 giây thì thôi chờ', (tester) async {
    ApiException? error;
    unawaited(failure(client((_) => Completer<http.Response>().future).get('/x')).then((e) => error = e));
    await tester.pump(const Duration(seconds: 14));
    expect(error, isNull);
    await tester.pump(const Duration(seconds: 2));
    expect(error?.code, 'NETWORK');
  });
}
