import 'dart:convert';

import 'package:app/labels.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

Map<String, dynamic> _item({
  String kind = 'MOVE',
  String status = 'PENDING',
  bool incoming = false,
  List<String> actions = const ['CANCEL'],
  String? note,
}) => {
  'request': {
    'id': 1,
    'code': 'DP-000001',
    'kind': kind,
    'status': status,
    'studentCode': 'SE180001',
    'studentName': 'Nguyễn Văn A',
    'bedLabel': 'DOM_A-101 / B1',
    'roomTypeName': 'Phòng 4 người',
    'partnerCode': kind == 'SWAP' ? 'SE180002' : null,
    'partnerName': kind == 'SWAP' && incoming ? 'Trần Văn B' : null,
    'partnerBedLabel': kind == 'SWAP' && incoming ? 'DOM_A-102 / B2' : null,
    'wantedRoomTypeId': null,
    'wantedRoomTypeName': null,
    'reason': 'Phòng ồn',
    'respondBy': kind == 'SWAP' ? '2026-11-05T13:00:00Z' : null,
    'decisionNote': note,
    'createdAt': '2026-11-02T14:15:00Z',
    'decidedAt': null,
  },
  'incoming': incoming,
  'actions': actions,
};

final _invitation = _item(kind: 'SWAP', status: 'INVITED', incoming: true, actions: ['ACCEPT', 'DECLINE']);

void main() {
  late FakeServer server;

  setUp(() {
    server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [stay()]
      ..data['/me/room-changes'] = <Object>[]
      ..data['/me/room-changes/options'] = {
        'canSend': true,
        'blockedReason': null,
        'roomTypes': [
          {'roomTypeId': 4, 'name': 'Phòng 4 người', 'price': 3000000, 'diff': 0},
          {'roomTypeId': 2, 'name': 'Phòng 2 người', 'price': 4200000, 'diff': 250000},
        ],
      };
  });

  Future<void> open(WidgetTester tester, {Size size = const Size(400, 800)}) async {
    await openApp(tester, server, tab: 'Phòng', size: size);
    await tapText(tester, 'Đổi phòng');
  }

  Iterable<http.Request> sent() => server.writes.where((r) => FakeServer.path(r) == '/me/room-changes');

  testWidgets('bị chặn: nêu lý do, nút gửi mờ', (tester) async {
    server.data['/me/room-changes/options'] = {
      'canSend': false,
      'blockedReason': 'Hãy thanh toán hóa đơn quá hạn trước khi xin đổi phòng',
      'roomTypes': <Object>[],
    };
    await open(tester);
    expect(find.text('Hãy thanh toán hóa đơn quá hạn trước khi xin đổi phòng'), findsOneWidget);
    expect(enabled(tester, 'Xin đổi phòng'), isFalse);
  });

  testWidgets('chuyển phòng: hiện tiền chênh, bắt buộc lý do, gửi loại mong muốn', (tester) async {
    await open(tester);
    await tapText(tester, 'Xin đổi phòng');
    expect(find.textContaining('hóa đơn hạn 7 ngày khi đơn được duyệt'), findsOneWidget);
    await tapText(tester, 'Gửi đơn');
    expect(sent(), isEmpty);
    expect(find.text('Nhập lý do.'), findsOneWidget);

    expect(find.textContaining('Thu thêm 250.000'), findsOneWidget);
    await tapText(tester, 'Phòng 2 người');
    await tester.enterText(find.byKey(const ValueKey('reason')), ' Phòng ồn ');
    await tapText(tester, 'Gửi đơn');
    expect(jsonDecode(sent().single.body), {'kind': 'MOVE', 'reason': 'Phòng ồn', 'wantedRoomTypeId': 2});
    expect(find.text('Xin đổi phòng'), findsOneWidget); // back on the list
  });

  testWidgets('hoán đổi: bắt buộc MSSV, gửi đã cắt khoảng trắng', (tester) async {
    await open(tester);
    await tapText(tester, 'Xin đổi phòng');
    await tapText(tester, 'Hoán đổi');
    await tester.enterText(find.byKey(const ValueKey('reason')), 'Gần lớp');
    await tapText(tester, 'Gửi đơn');
    expect(sent(), isEmpty);
    expect(find.text('Nhập MSSV.'), findsOneWidget);
    await tester.enterText(find.byKey(const ValueKey('partner')), ' SE180002 ');
    await tester.pump();
    expect(find.text('Nhập MSSV.'), findsNothing);
    await tapText(tester, 'Gửi đơn');
    expect(jsonDecode(sent().single.body), {'kind': 'SWAP', 'reason': 'Gần lớp', 'partnerStudentCode': 'SE180002'});
  });

  testWidgets('lời mời: đồng ý phải xác nhận, nêu giường sẽ chuyển tới', (tester) async {
    server.data['/me/room-changes'] = [_invitation];
    await open(tester);
    await tapText(tester, 'Đồng ý');
    expect(find.textContaining('bạn chuyển sang giường DOM_A-101 / B1'), findsOneWidget);
    expect(server.writes, isEmpty);
    await tapText(tester, 'Đồng ý hoán đổi');
    expect(server.writes.map(FakeServer.path), ['/me/room-changes/1/accept']);
  });

  testWidgets('lời mời: từ chối', (tester) async {
    server.data['/me/room-changes'] = [_invitation];
    await open(tester);
    await tapText(tester, 'Từ chối');
    await tapText(tester, 'Từ chối lời mời');
    expect(server.writes.map(FakeServer.path), ['/me/room-changes/1/decline']);
  });

  testWidgets('hủy phải xác nhận; bị từ chối thì tải lại', (tester) async {
    server.data['/me/room-changes'] = [_item()];
    server.onWrite = (_) =>
        jsonResponse({'code': 'REQUEST_CLOSED', 'message': 'Đơn này đã thay đổi, hãy tải lại'}, 409);
    await open(tester);
    await tapText(tester, 'Hủy đơn');
    expect(server.writes, isEmpty);
    final before = server.reads('/me/room-changes');
    await tapText(tester, 'Đồng ý hủy');
    expect(server.writes.map(FakeServer.path), ['/me/room-changes/1/cancel']);
    expect(find.text('Đơn này đã thay đổi, hãy tải lại'), findsOneWidget);
    expect(server.reads('/me/room-changes'), greaterThan(before));
  });

  testWidgets('ở quá hạn thì không có nút Đổi phòng', (tester) async {
    server.data['/me/stays'] = [
      stay({'status': 'OVERSTAY'}),
    ];
    await openApp(tester, server, tab: 'Phòng');
    expect(find.text('Sửa chữa'), findsOneWidget);
    expect(find.text('Đổi phòng'), findsNothing);
  });

  for (final status in ['OVERSTAY', 'CHECKED_OUT']) {
    testWidgets('$status: vẫn xem lại được đơn cũ, không gửi được đơn mới', (tester) async {
      server.data['/me/stays'] = [
        stay({'status': status}),
      ];
      server.data['/me/room-changes'] = [_item(status: 'REJECTED', actions: const [], note: 'Hết giường')];
      await openApp(tester, server, tab: 'Phòng');
      await tapText(tester, 'Xem đơn đổi phòng cũ');
      expect(find.text('Ghi chú: Hết giường'), findsOneWidget);
      expect(find.text('Xin đổi phòng'), findsNothing);
    });
  }

  testWidgets('màn nhỏ, chữ to: không tràn', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    server.data['/me/room-changes'] = [
      _invitation,
      _item(kind: 'SWAP', status: 'DECLINED', actions: const [], note: 'Lượt ở đã thay đổi'),
    ];
    await open(tester, size: const Size(360, 640));
    await tapText(tester, 'Xin đổi phòng');
    await tapText(tester, 'Hoán đổi');
    await tapText(tester, 'Gửi đơn');
  });

  test('nhãn đủ mọi mã', () {
    expect(roomChangeKind.keys, ['MOVE', 'SWAP']);
    expect(
      roomChangeStatus.keys,
      containsAll(['INVITED', 'PENDING', 'APPROVED', 'REJECTED', 'DECLINED', 'EXPIRED', 'CANCELLED']),
    );
  });
}
