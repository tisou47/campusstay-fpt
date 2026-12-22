import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

void main() {
  late FakeServer server;
  setUp(() => server = FakeServer());

  Map<String, Object?> late([Map<String, Object?> changes = const {}]) => {
    'canRequest': false,
    'earliest': null,
    'latest': null,
    'status': null,
    'requestedOn': null,
    'approvedOn': null,
    'decisionNote': null,
    ...changes,
  };

  Future<void> open(WidgetTester tester, Map<String, Object?>? lateCheckIn, {String deadline = '2027-01-18'}) async {
    server.data['/me/room'] = fixture('room_assigned');
    server.data['/me/stays'] = [
      nextStay({'moveInOn': '2027-01-04', 'checkInDeadline': deadline, 'lateCheckIn': lateCheckIn}),
    ];
    await openApp(tester, server, tab: 'Phòng');
  }

  testWidgets('chưa nhận phòng: ghi hạn; xin muộn được thì gửi lý do và ngày trong giới hạn', (tester) async {
    await open(tester, late({'canRequest': true, 'earliest': '2027-01-19', 'latest': '2027-02-01'}));
    expect(find.text('Hạn nhận phòng: 18/01/2027'), findsOneWidget);
    await tapText(tester, 'Xin nhận phòng muộn');
    expect(find.text('Mỗi kỳ chỉ xin được một lần, kể cả khi bị từ chối.'), findsOneWidget);
    expect(find.text('Chọn ngày từ 19/01/2027 đến 01/02/2027'), findsOneWidget);

    await tapText(tester, 'Chọn ngày đến');
    await tester.tap(find.text('25'));
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.text('Ngày đến: 25/01/2027'), findsOneWidget);

    final send = find.widgetWithText(FilledButton, 'Gửi đơn');
    await tester.enterText(find.byKey(const ValueKey('reason')), 'Ngắn');
    await tester.pump();
    expect(tester.widget<FilledButton>(send).onPressed, isNull);
    await tester.enterText(find.byKey(const ValueKey('reason')), 'Đi thực tập ở Đà Nẵng tới cuối tháng');
    await tester.pump();
    server.onWrite = (_) => jsonResponse(late({'status': 'PENDING', 'requestedOn': '2027-01-25'}), 201);
    await tester.ensureVisible(send);
    await tester.tap(send);
    await tester.pumpAndSettle();
    expect(server.writes.single.url.path, endsWith('/me/late-checkin'));
    expect(jsonDecode(server.writes.single.body), {
      'bookingId': 34,
      'reason': 'Đi thực tập ở Đà Nẵng tới cuối tháng',
      'requestedOn': '2027-01-25',
    });
  });

  testWidgets('không xin được thì không có nút', (tester) async {
    await open(tester, late());
    expect(find.text('Hạn nhận phòng: 18/01/2027'), findsOneWidget);
    expect(find.text('Xin nhận phòng muộn'), findsNothing);
  });

  testWidgets('đơn chờ duyệt, đã duyệt, bị từ chối', (tester) async {
    await open(tester, late({'status': 'PENDING', 'requestedOn': '2027-01-25'}));
    expect(find.text('Đang chờ duyệt, xin đến ngày 25/01/2027'), findsOneWidget);

    await tester.pumpWidget(const SizedBox());
    await open(
      tester,
      late({'status': 'APPROVED', 'requestedOn': '2027-01-25', 'approvedOn': '2027-01-22'}),
      deadline: '2027-01-22',
    );
    expect(find.text('Được nhận phòng muộn tới hết ngày 22/01/2027'), findsOneWidget);

    await tester.pumpWidget(const SizedBox());
    await open(
      tester,
      late({'status': 'REJECTED', 'requestedOn': '2027-01-25', 'decisionNote': 'Không có giấy xác nhận'}),
    );
    expect(find.text('Đơn xin nhận phòng muộn bị từ chối'), findsOneWidget);
    expect(find.text('Lý do: Không có giấy xác nhận'), findsOneWidget);
    expect(find.text('Hạn nhận phòng: 18/01/2027'), findsOneWidget);
  });

  testWidgets('máy chủ cũ không gửi hạn và đơn: màn như cũ', (tester) async {
    server.data['/me/room'] = fixture('room_assigned');
    server.data['/me/stays'] = [nextStay()];
    await openApp(tester, server, tab: 'Phòng');
    expect(find.text('Được nhận phòng từ 01/01/2027'), findsOneWidget);
    expect(find.textContaining('Hạn nhận phòng'), findsNothing);
    expect(find.text('Xin nhận phòng muộn'), findsNothing);
  });
}
