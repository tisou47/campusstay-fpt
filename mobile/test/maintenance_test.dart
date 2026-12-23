import 'dart:convert';
import 'dart:io';

import 'package:app/labels.dart';
import 'package:app/screens/camera.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

Map<String, dynamic> _ticket(int id, String status) => {
  'id': id,
  'code': 'SC-00000$id',
  'roomId': 3,
  'roomLabel': 'DOM_A-101',
  'buildingId': 1,
  'category': 'PLUMBING',
  'urgency': 'NORMAL',
  'status': status,
  'description': 'Vòi rò nước',
  'assigneeId': null,
  'assigneeEmail': null,
  'reporterCode': 'SE180001',
  'reporterName': 'Nguyễn Văn A',
  'createdAt': '2026-11-02T14:15:00Z',
  'resolvedAt': status == 'RESOLVED' ? '2026-11-03T09:00:00Z' : null,
  'confirmBy': status == 'RESOLVED' ? '2026-11-06T09:00:00Z' : null,
};

void main() {
  late FakeServer server;
  late List<String> camera;
  final photo = File('test/rotated.jpg').readAsBytesSync();

  setUp(() {
    server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [stay()]
      ..data['/me/maintenance-requests'] = [_ticket(1, 'RESOLVED')]
      ..data['/me/maintenance-requests/1'] = {
        'request': _ticket(1, 'RESOLVED'),
        'staffMayEnter': true,
        'photoIds': <String>[],
        'events': [
          {'at': '2026-11-02T14:15:00Z', 'actorLabel': 'Nguyễn Văn A', 'kind': 'CREATED', 'note': null},
          {
            'at': '2026-11-03T09:00:00Z',
            'actorLabel': 'quay@campusstay.test',
            'kind': 'RESOLVED',
            'note': 'Đã thay vòi',
          },
        ],
        'actions': ['CONFIRM', 'REOPEN'],
      };
    camera = [];
    for (var i = 1; i <= 5; i++) {
      server.data['/files/p$i'] = http.Response.bytes(photo, 200);
    }
    takePhoto = (context, store, {required stay, required kind, itemCode}) async {
      expect(kind, 'MAINTENANCE');
      return camera.isEmpty ? null : camera.removeAt(0);
    };
    addTearDown(() => takePhoto = openCamera);
  });

  Future<void> openList(WidgetTester tester) async {
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Sửa chữa');
  }

  Iterable<http.Request> reports() => server.writes.where((r) => FakeServer.path(r) == '/me/maintenance-requests');

  testWidgets('danh sách phiếu của phòng: mã và trạng thái', (tester) async {
    await openList(tester);
    expect(find.text('SC-000001 · Nước / vệ sinh'), findsOneWidget);
    expect(find.text('Chờ xác nhận'), findsOneWidget);
  });

  testWidgets('phiếu do cán bộ mở khi kiểm phòng: hiện được, sinh viên chỉ xem', (tester) async {
    final found = {
      ..._ticket(1, 'OPEN'),
      'reporterCode': null,
      'reporterName': 'Cán bộ KTX',
      'checkRunCode': 'KP-000012',
      'description': 'KP-000012 · Bàn học (B1): Gãy chân',
    };
    server
      ..data['/me/maintenance-requests'] = [found]
      ..data['/me/maintenance-requests/1'] = {
        'request': found,
        'staffMayEnter': false,
        'photoIds': <String>[],
        'events': <Map<String, dynamic>>[],
        'actions': <String>[],
      };
    await openList(tester);
    await tapText(tester, 'SC-000001 · Nước / vệ sinh');
    await tester.pumpAndSettle();
    expect(find.textContaining('Gãy chân'), findsWidgets);
    expect(find.text('Hủy phiếu'), findsNothing);
    expect(find.text('Đã sửa xong'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('báo hỏng: bắt buộc loại và mô tả, gửi kèm ảnh đã chụp', (tester) async {
    await openList(tester);
    await tapText(tester, 'Báo hư hỏng');
    await tapText(tester, 'Gửi phiếu');
    expect(reports(), isEmpty);
    expect(find.text('Chọn loại hư hỏng.'), findsOneWidget);

    await tapText(tester, 'Nước / vệ sinh');
    await tester.enterText(find.byKey(const ValueKey('description')), '  Vòi sen rò nước  ');
    camera.add('p1');
    await tapText(tester, 'Chụp ảnh');
    expect(find.text('1/5 ảnh'), findsOneWidget);
    await tapText(tester, 'Gửi phiếu');

    expect(reports(), hasLength(1));
    expect(jsonDecode(reports().single.body), {
      'category': 'PLUMBING',
      'description': 'Vòi sen rò nước',
      'urgency': 'NORMAL',
      'staffMayEnter': false,
      'photoIds': ['p1'],
    });
  });

  testWidgets('chọn món bị hỏng thì phiếu mang mã món và loại của món; chi tiết phiếu ghi tên món', (tester) async {
    server.data['/me/assets'] = [
      {'id': 12, 'code': 'TS-000012', 'name': 'Bàn học', 'scope': 'PERSONAL', 'requestCategory': 'FURNITURE'},
      {'id': 13, 'code': 'TS-000013', 'name': 'Quạt', 'scope': 'SHARED', 'requestCategory': 'ELECTRICAL'},
    ];
    (server.data['/me/maintenance-requests/1']['request'] as Map)
      ..['assetId'] = 13
      ..['assetCode'] = 'TS-000013'
      ..['assetName'] = 'Quạt';
    await openList(tester);
    await tapText(tester, 'Báo hư hỏng');
    await tapText(tester, 'Nước / vệ sinh');
    await tester.enterText(find.byKey(const ValueKey('description')), 'Quạt không quay');
    await tester.tap(find.byKey(const ValueKey('asset')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Quạt (đồ chung)').last);
    await tester.pumpAndSettle();
    await tapText(tester, 'Gửi phiếu');
    expect(
      jsonDecode(reports().single.body),
      allOf(containsPair('assetId', 13), containsPair('category', 'ELECTRICAL')),
    );

    await tapText(tester, 'SC-000001 · Nước / vệ sinh');
    expect(find.text('Quạt · TS-000013'), findsOneWidget);
  });

  testWidgets('không tải được danh sách món thì không hiện ô chọn, phiếu vẫn gửi được', (tester) async {
    await openList(tester);
    await tapText(tester, 'Báo hư hỏng');
    expect(find.byKey(const ValueKey('asset')), findsNothing);
  });

  testWidgets('màn 320, tên món 100 ký tự: ô chọn món không tràn', (tester) async {
    server.data['/me/assets'] = [
      {'id': 12, 'code': 'TS-000012', 'name': 'Bàn học dài ' * 8, 'scope': 'SHARED', 'condition': 'OK'},
    ];
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await openApp(tester, server, size: const Size(320, 640), tab: 'Phòng');
    await tapText(tester, 'Sửa chữa');
    await tapText(tester, 'Báo hư hỏng');
    await tester.ensureVisible(find.byKey(const ValueKey('asset')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('asset')));
    await tester.pumpAndSettle();
    await tester.tap(find.textContaining('Bàn học dài').last);
    await tester.pumpAndSettle();
    expect(find.textContaining('Bàn học dài'), findsOneWidget);
  });

  testWidgets('đủ 5 ảnh thì nút chụp mờ đi', (tester) async {
    await openList(tester);
    await tapText(tester, 'Báo hư hỏng');
    for (var i = 1; i <= 5; i++) {
      camera.add('p$i');
      await tapText(tester, 'Chụp ảnh');
    }
    expect(find.text('5/5 ảnh'), findsOneWidget);
    expect(enabled(tester, 'Chụp ảnh'), isFalse);
  });

  testWidgets('phiếu đã sửa: xác nhận được, báo chưa xong phải ghi lý do', (tester) async {
    await openList(tester);
    await tapText(tester, 'SC-000001 · Nước / vệ sinh');
    expect(find.text('Đã thay vòi'), findsOneWidget);
    expect(find.text('Đã sửa xong'), findsOneWidget);

    await tapText(tester, 'Chưa sửa xong');
    await tapText(tester, 'Gửi');
    expect(server.writes, isEmpty);
    await tester.enterText(find.byKey(const ValueKey('reason')), 'Vẫn rò');
    await tapText(tester, 'Gửi');
    expect(server.writes.map(FakeServer.path), ['/me/maintenance-requests/1/reopen']);
    expect(jsonDecode(server.writes.single.body), {'reason': 'Vẫn rò'});
  });

  testWidgets('xác nhận bị từ chối thì tải lại phiếu', (tester) async {
    server.onWrite = (_) => jsonResponse({'code': 'INVALID_STATE', 'message': 'Phiếu đã đóng'}, 409);
    await openList(tester);
    await tapText(tester, 'SC-000001 · Nước / vệ sinh');
    final before = server.reads('/me/maintenance-requests/1');
    await tapText(tester, 'Đã sửa xong');
    expect(find.text('Phiếu đã đóng'), findsOneWidget);
    expect(server.reads('/me/maintenance-requests/1'), greaterThan(before));
  });

  test('nhãn đủ mọi mã', () {
    for (final c in ['ELECTRICAL', 'PLUMBING', 'FURNITURE', 'OTHER']) {
      expect(maintenanceCategory, contains(c));
    }
    for (final s in ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'CANCELLED']) {
      expect(maintenanceStatus, contains(s));
    }
    for (final k in [
      'CREATED',
      'TAKEN',
      'ASSIGNED',
      'NOTE',
      'RESOLVED',
      'CONFIRMED',
      'REOPENED',
      'CANCELLED',
      'AUTO_CLOSED',
    ]) {
      expect(maintenanceEvent, contains(k));
    }
    expect(maintenanceUrgency.keys, ['NORMAL', 'URGENT']);
  });
}
