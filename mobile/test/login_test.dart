import 'dart:convert';

import 'package:app/main.dart';
import 'package:app/session.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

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

void main() {
  late MemoryStorage storage;
  late List<http.Request> sent;
  late Map<String, http.Response> answers;

  http.Response json(int status, Object body) => http.Response.bytes(utf8.encode(jsonEncode(body)), status);

  setUp(() {
    storage = MemoryStorage();
    sent = [];
    answers = {
      '/auth/otp/request': json(202, {'message': 'x'}),
      '/auth/otp/verify': json(200, {'accessToken': 'tok', 'expiresAt': 'x'}),
    };
  });

  Future<Session> open(WidgetTester tester) async {
    final session = Session(
      storage: storage,
      base: 'https://x.test',
      client: MockClient((r) async {
        sent.add(r);
        return answers[r.url.path.replaceFirst('/api/v1', '')] ?? http.Response('', 502);
      }),
    );
    await session.load();
    await tester.pumpWidget(CampusStayApp(session: session));
    await tester.pumpAndSettle();
    return session;
  }

  Future<void> requestCode(WidgetTester tester) async {
    await tester.enterText(find.byType(TextFormField), ' se180123 ');
    await tester.tap(find.text('Gửi mã'));
    await tester.pumpAndSettle();
  }

  Future<void> enterCode(WidgetTester tester, String code) async {
    await tester.enterText(find.byType(TextFormField), code);
    await tester.tap(find.text('Đăng nhập'));
    await tester.pumpAndSettle();
  }

  testWidgets('MSSV trống thì không gửi', (tester) async {
    await open(tester);
    await tester.enterText(find.byType(TextFormField), '   ');
    await tester.tap(find.text('Gửi mã'));
    await tester.pumpAndSettle();
    expect(find.text('Nhập MSSV'), findsOneWidget);
    expect(sent, isEmpty);
  });

  testWidgets('gửi mã xong sang bước nhập mã, câu không lộ MSSV có tồn tại hay không', (tester) async {
    await open(tester);
    await requestCode(tester);
    expect(jsonDecode(sent.single.body), {'studentCode': 'SE180123'});
    expect(find.text('Mã 6 số cho SE180123'), findsOneWidget);
    expect(
      find.text('Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn. Mã có hiệu lực 5 phút.'),
      findsOneWidget,
    );
  });

  testWidgets('gửi mã lỗi mạng thì ở lại bước nhập MSSV', (tester) async {
    answers.remove('/auth/otp/request');
    await open(tester);
    await requestCode(tester);
    expect(find.text('Máy chủ đang bận, hãy thử lại'), findsOneWidget);
    expect(find.text('Gửi mã'), findsOneWidget);
  });

  testWidgets('"Gửi lại" khóa 60 giây', (tester) async {
    await open(tester);
    await requestCode(tester);
    await tester.tap(find.textContaining('Gửi lại ('));
    await tester.pump();
    expect(sent, hasLength(1));
    for (var i = 0; i < 60; i++) {
      await tester.pump(const Duration(seconds: 1));
    }
    await tester.tap(find.text('Gửi lại'));
    await tester.pumpAndSettle();
    expect(sent, hasLength(2));
    expect(find.textContaining('Gửi lại ('), findsOneWidget);
  });

  testWidgets('"Đổi MSSV" quay về bước đầu', (tester) async {
    await open(tester);
    await requestCode(tester);
    await tester.tap(find.text('Đổi MSSV'));
    await tester.pumpAndSettle();
    expect(find.text('Gửi mã'), findsOneWidget);
  });

  testWidgets('mã phải đủ 6 số', (tester) async {
    await open(tester);
    await requestCode(tester);
    await enterCode(tester, '12345');
    expect(find.text('Mã gồm 6 chữ số'), findsOneWidget);
    expect(sent, hasLength(1));
  });

  testWidgets('sai mã thì ở lại màn, hiện câu của backend', (tester) async {
    answers['/auth/otp/verify'] = json(401, {
      'code': 'INVALID_OTP',
      'message': 'Mã đăng nhập không đúng hoặc đã hết hạn',
    });
    await open(tester);
    await requestCode(tester);
    await enterCode(tester, '000000');
    expect(find.text('Mã đăng nhập không đúng hoặc đã hết hạn'), findsOneWidget);
    expect(find.text('Mã 6 số cho SE180123'), findsOneWidget);
    expect(storage.value, isNull);
  });

  testWidgets('đúng mã thì lưu token và vào màn chính', (tester) async {
    await open(tester);
    await requestCode(tester);
    await enterCode(tester, '123456');
    expect(jsonDecode(sent[1].body), {'studentCode': 'SE180123', 'code': '123456', 'app': true});
    expect(storage.value, 'tok');
    expect(find.byType(NavigationBar), findsOneWidget);
  });

  testWidgets('kho khóa không ghi được thì vẫn vào được', (tester) async {
    await open(tester);
    await requestCode(tester);
    storage.broken = true;
    await enterCode(tester, '123456');
    expect(find.byType(NavigationBar), findsOneWidget);
  });

  testWidgets('mở lại app còn token thì vào thẳng', (tester) async {
    storage.value = 'tok';
    await open(tester);
    expect(find.byType(NavigationBar), findsOneWidget);
  });

  testWidgets('kho khóa đọc lỗi thì ra màn đăng nhập', (tester) async {
    storage
      ..value = 'tok'
      ..broken = true;
    await open(tester);
    expect(find.text('Gửi mã'), findsOneWidget);
  });

  testWidgets('401 khi đang dùng thì về đăng nhập, xóa token', (tester) async {
    storage.value = 'tok';
    final session = await open(tester);
    answers['/me/room'] = json(401, {'code': 'UNAUTHORIZED', 'message': 'x'});
    await session.api.get('/me/room').catchError((_) => null);
    await tester.pumpAndSettle();
    expect(find.text('Phiên đăng nhập đã hết'), findsOneWidget);
    expect(find.text('Gửi mã'), findsOneWidget);
    expect(storage.value, isNull);
  });

  testWidgets('rời app mở email, kể cả khi Android đã tắt app, quay lại vẫn ở bước nhập mã', (tester) async {
    await open(tester);
    await requestCode(tester);
    await tester.restartAndRestore();
    expect(find.text('Mã 6 số cho SE180123'), findsOneWidget);
    await enterCode(tester, '123456');
    expect(storage.value, 'tok');
  });
}
