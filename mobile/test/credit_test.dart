import 'package:app/models.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  testWidgets('đủ điểm: điểm, vi phạm đang tính và đã hủy', (tester) async {
    await openApp(tester, server);
    expect(find.text('Điểm uy tín'), findsOneWidget);
    expect(find.text('90 / 100'), findsOneWidget);
    expect(find.text('Bạn đủ điểm đăng ký ở KTX (tối thiểu 50)'), findsOneWidget);
    expect(find.text('Đưa người ngoài vào phòng sau 22 giờ'), findsOneWidget);
    expect(find.text('20/10/2026'), findsOneWidget);
    expect(find.text('−10 điểm'), findsOneWidget);
    expect(find.text('Đang tính'), findsOneWidget);
    expect(find.text('Đã hủy'), findsOneWidget);
    expect(find.text('Hủy lúc 08/10/2026 10:30: Ghi nhầm phòng bên cạnh'), findsOneWidget);
  });

  testWidgets('dưới mức; chưa có vi phạm', (tester) async {
    server.data['/me/credit'].addAll({'score': 45, 'violations': []});
    await openApp(tester, server);
    expect(find.text('45 / 100'), findsOneWidget);
    expect(find.text('Điểm của bạn dưới mức tối thiểu 50 nên chưa đăng ký được KTX'), findsOneWidget);
    expect(find.text('Bạn chưa có vi phạm nào.'), findsOneWidget);
  });

  testWidgets('không tải được thì nói rõ, không hiện điểm hay "chưa có vi phạm"', (tester) async {
    server.data['/me/credit'] = null;
    await openApp(tester, server);
    expect(find.text('Không tải được điểm uy tín.'), findsWidgets);
    expect(find.textContaining('/ 100'), findsNothing);
    expect(find.text('Bạn chưa có vi phạm nào.'), findsNothing);
    server.data['/me/credit'] = fixture('credit');
    await tapText(tester, 'Thử lại');
    expect(find.text('90 / 100'), findsOneWidget);
  });

  test('máy chủ cũ chưa gửi điểm thì không coi là điểm thấp', () {
    final json = fixture('registration_open')
      ..remove('creditScore')
      ..remove('creditMinToRegister');
    expect(Registration.fromJson(json).lowCredit, isFalse);
    expect(Registration.fromJson(fixture('registration_open')..['creditScore'] = 49).lowCredit, isTrue);
    expect(Registration.fromJson(fixture('registration_open')..['creditScore'] = 50).lowCredit, isFalse);
  });
}
