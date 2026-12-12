import 'dart:async';
import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Finder question(int i) => find.byType(SegmentedButton<int>).at(i);

  Future<void> choose(WidgetTester tester, int i, int level) async {
    final target = find.descendant(of: question(i), matching: find.text('$level'));
    await tester.ensureVisible(target);
    await tester.pumpAndSettle();
    await tester.tap(target);
    await tester.pumpAndSettle();
  }

  testWidgets('thiếu câu thì không gửi và chỉ ra câu thiếu', (tester) async {
    server.data['/me/survey'] = fixture('survey_empty');
    await openApp(tester, server);
    expect(find.textContaining('Bạn chưa làm khảo sát.'), findsOneWidget);
    await tapText(tester, 'Làm khảo sát');
    expect(find.text('1 = Trước 22h'), findsOneWidget);
    expect(find.text('5 = Sau 1h sáng'), findsOneWidget);
    expect(find.textContaining('câu mới'), findsNothing);
    await choose(tester, 0, 1);
    await tapText(tester, 'Lưu câu trả lời');
    expect(server.writes, isEmpty);
    expect(find.text('Hãy chọn một mức'), findsNWidgets(5));
  });

  testWidgets('trả lời đủ thì lưu, Trang chủ đổi theo', (tester) async {
    server.data['/me/survey'] = fixture('survey_empty');
    await openApp(tester, server);
    await tapText(tester, 'Làm khảo sát');
    for (var i = 0; i < 6; i++) {
      await choose(tester, i, i % 5 + 1);
    }
    server.onWrite = (_) => jsonResponse(server.data['/me/survey'] = fixture('survey_done'));
    await tapText(tester, 'Lưu câu trả lời');
    expect(jsonDecode(server.writes.single.body), {
      'answers': {'SLEEP_TIME': 1, 'WAKE_TIME': 2, 'CLEANLINESS': 3, 'NOISE': 4, 'GUESTS': 5, 'STUDY_IN_ROOM': 1},
    });
    expect(find.text('Đã lưu câu trả lời'), findsOneWidget);
    expect(find.textContaining('Đã làm khảo sát, cập nhật lúc 01/12/2026 08:00'), findsOneWidget);
  });

  testWidgets('sửa khảo sát hiện sẵn câu cũ; câu mới được đánh dấu', (tester) async {
    server.data['/me/survey']
      ..['answers'].remove('NOISE')
      ..['missing'] = ['NOISE'];
    await openApp(tester, server);
    expect(find.text('Có câu hỏi mới (1 câu). Hãy trả lời thêm.'), findsOneWidget);
    await tapText(tester, 'Xem / sửa khảo sát');
    expect(tester.widget<SegmentedButton<int>>(question(2)).selected, {3});
    expect(tester.widget<SegmentedButton<int>>(question(3)).selected, isEmpty);
    expect(find.text('4. Bạn chịu được tiếng ồn trong phòng tới đâu? (câu mới)'), findsOneWidget);
  });

  testWidgets('bấm quay lại lúc đang lưu thì về Trang chủ, không đóng nhầm thêm màn', (tester) async {
    await openApp(tester, server);
    await tapText(tester, 'Xem / sửa khảo sát');
    final answer = Completer<dynamic>();
    server.onWrite = (_) {
      server.data['/me/survey'] = answer.future;
      return jsonResponse({});
    };
    await tapText(tester, 'Lưu câu trả lời');
    await tester.tap(find.byType(BackButton));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));
    answer.complete(fixture('survey_done'));
    await tester.pumpAndSettle();
    expect(find.byType(NavigationBar), findsOneWidget);
  });

  testWidgets('lưu lỗi thì ở lại màn, giữ câu trả lời', (tester) async {
    await openApp(tester, server);
    await tapText(tester, 'Xem / sửa khảo sát');
    await choose(tester, 0, 5);
    server.down = true;
    await tapText(tester, 'Lưu câu trả lời');
    expect(find.text('Không kết nối được máy chủ'), findsOneWidget);
    expect(tester.widget<SegmentedButton<int>>(question(0)).selected, {5});
    expect(enabled(tester, 'Lưu câu trả lời'), isTrue);
  });
}
