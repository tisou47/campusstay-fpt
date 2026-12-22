import 'package:app/screens/invoice_detail.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

/// A layout overflow fails a widget test by itself; these open every screen at 360 wide with 1.3× text.
void main() {
  Future<void> open(WidgetTester tester, FakeServer server, {String? tab}) async {
    qrClient = MockClient((_) async => http.Response('', 500));
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await openApp(tester, server, size: const Size(360, 640), tab: tab);
  }

  testWidgets('trang chủ, hồ sơ, đăng nhập', (tester) async {
    final server = FakeServer()..data['/me/room'] = fixture('room_assigned');
    await open(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Hồ sơ');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Đăng xuất');
    await tester.enterText(find.byType(TextFormField), 'SE180123');
    await tapText(tester, 'Gửi mã');
    expect(find.text('Đổi MSSV'), findsOneWidget);
  });

  testWidgets('hồ sơ: thông báo dữ liệu, xin xóa bị từ chối với lý do 500 ký tự liền, rồi hộp hỏi lại', (tester) async {
    final server = FakeServer()
      ..data['/me/privacy'] = {
        'noticeVersion': '2026-12',
        'readVersion': null,
        'readAt': null,
        'erasure': {
          'id': 3,
          'status': 'REJECTED',
          'reason': null,
          'requestedAt': '2026-12-20T03:00:00Z',
          'decidedAt': '2026-12-21T03:00:00Z',
          'note': 'z' * 500,
        },
        'blockers': <String>[],
      };
    await open(tester, server);
    await tester.tap(find.byTooltip('Tài khoản'));
    await tester.pumpAndSettle();
    await tapText(tester, 'Hồ sơ');
    expect(find.textContaining('zzzz'), findsOneWidget);
    await tapText(tester, 'Yêu cầu xóa dữ liệu');
    expect(find.text('Gửi yêu cầu'), findsOneWidget);
  });

  testWidgets('phòng: ngày gia đình bị hủy với lý do 500 ký tự liền, rồi màn đăng ký người thân', (tester) async {
    Map<String, Object?> day(int id, String? cancelReason) => {
      'id': id,
      'title': 'Ngày gia đình tháng 1 của ký túc xá FPT, khu sinh hoạt chung',
      'area': 'Sảnh tầng 1 tòa A',
      'note': 'y' * 300,
      'heldOn': '2027-01-10',
      'buildingCodes': ['DOM_A', 'DOM_B', 'DOM_C'],
      'registrationClosesAt': '2027-01-08T10:00:00Z',
      'maxGuests': 3,
      'cancelReason': cancelReason,
      'canRegister': cancelReason == null,
      'slots': [
        {'id': 11, 'startsAt': '2027-01-10T02:00:00Z', 'endsAt': '2027-01-10T04:00:00Z', 'remaining': 0},
        {'id': 12, 'startsAt': '2027-01-10T07:00:00Z', 'endsAt': '2027-01-10T09:00:00Z', 'remaining': 4000},
      ],
      'registration': cancelReason == null
          ? null
          : {
              'slotId': 12,
              'startsAt': '2027-01-10T07:00:00Z',
              'endsAt': '2027-01-10T09:00:00Z',
              'canCancel': false,
              'guests': [
                {
                  'id': 1,
                  'fullName': 'Nguyễn Thị ' * 9,
                  'relationship': 'Bà ngoại',
                  'birthYear': 1950,
                  'status': 'OVERDUE',
                },
              ],
            },
    };
    final server = FakeServer()..data['/me/family-days'] = [day(3, 'z' * 500), day(4, null)];
    await open(tester, server, tab: 'Phòng');
    await tester.scrollUntilVisible(find.textContaining('zzzz'), 200);
    await tapText(tester, 'Đăng ký người thân');
    await tapText(tester, 'Thêm người thân');
    await tapText(tester, 'Thêm người thân');
    expect(find.text('Người thân 3'), findsOneWidget);
  });

  testWidgets('khảo sát', (tester) async {
    await open(tester, FakeServer()..data['/me/survey'] = fixture('survey_empty'));
    await tapText(tester, 'Làm khảo sát');
    await tapText(tester, 'Lưu câu trả lời');
    expect(find.text('Hãy chọn một mức'), findsWidgets);
  });

  for (final name in [
    'registration_open',
    'registration_renewal',
    'registration_renewal_not_for_me',
    'registration_pending_group',
    'registration_waiting',
  ]) {
    testWidgets('đăng ký: $name', (tester) async {
      final server = FakeServer()
        ..data['/me/registration'] = fixture(name)
        ..data['/me/invoices'] = (fixture('invoices_unpaid')..[0]['applicationId'] = 46);
      await open(tester, server, tab: 'Đăng ký');
      if (name == 'registration_open') {
        await tester.ensureVisible(find.text('Giữ chỗ').first);
        await tester.pumpAndSettle();
        await tester.tap(find.text('Giữ chỗ').first);
        await tester.pumpAndSettle();
        await tapText(tester, 'Vào nhóm bằng mã');
      }
    });
  }

  for (final name in ['invoices_partial', 'invoices_paid', 'invoices_utility', 'invoices_cancelled']) {
    testWidgets('hóa đơn: $name', (tester) async {
      final server = FakeServer()..data['/me/invoices'] = fixture(name);
      await open(tester, server, tab: 'Hóa đơn');
      await tapText(tester, server.data['/me/invoices'][0]['code']);
      expect(find.text('Tổng cộng'), findsOneWidget);
    });
  }

  testWidgets('phòng', (tester) async {
    final server = FakeServer()
      ..data['/me/room'] = fixture('room_assigned')
      ..data['/me/stays'] = [
        nextStay({'checkInAllowed': true}),
        stay({'reportDueAt': '2026-12-10T03:00:00Z', 'renewedSameBed': true}),
        stay({'bookingId': 2, 'status': 'OVERSTAY'}),
        stay({'bookingId': 3, 'status': 'CHECKOUT_REVIEW', 'reviewDueAt': '2026-12-14T03:00:00Z'}),
        stay({'bookingId': 4, 'status': 'CHECKED_OUT', 'checkOutDate': '2026-12-11'}),
      ]
      ..data['/me/door-code'] = {'code': '12345678', 'message': null};
    await open(tester, server, tab: 'Phòng');
    await tapText(tester, 'Xem mã cửa');
    expect(find.text('12345678'), findsOneWidget);
    expect(find.text('Bạn cùng phòng kỳ Spring2027 (5)'), findsOneWidget);
  });

  testWidgets('phòng: quyết định rời với ghi chú 500 ký tự liền, màn 320', (tester) async {
    final server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [
        stay({
          'termination': {'reason': 'SCHOOL', 'note': 'x' * 500, 'leaveBy': '2026-11-10', 'overdue': false},
        }),
      ];
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await openApp(tester, server, size: const Size(320, 640), tab: 'Phòng');
    expect(find.textContaining('xxxx'), findsOneWidget);
  });

  testWidgets('hóa đơn: báo đã chuyển bị từ chối với lý do 500 ký tự liền, rồi màn báo lại', (tester) async {
    final server = FakeServer()
      ..data['/me/invoices'] = [
        {
          ...fixture('invoices_unpaid')[0],
          'canReport': true,
          'report': {
            'status': 'REJECTED',
            'amount': 2500000,
            'transferredOn': '2026-11-02',
            'reference': 'FT123',
            'rejectReason': 'z' * 500,
            'createdAt': '2026-11-02T03:00:00Z',
            'decidedAt': '2026-11-03T03:00:00Z',
          },
        },
      ];
    await open(tester, server, tab: 'Hóa đơn');
    await tapText(tester, 'CS00000045');
    expect(find.textContaining('zzzz'), findsOneWidget);
    await tapText(tester, 'Tôi đã chuyển khoản');
    expect(find.text('Gửi báo cáo'), findsOneWidget);
  });

  testWidgets('phòng: hạn nhận phòng, đơn bị từ chối với lý do 500 ký tự liền, màn xin muộn', (tester) async {
    final late = {
      'canRequest': true,
      'earliest': '2027-01-19',
      'latest': '2027-02-01',
      'status': 'REJECTED',
      'requestedOn': '2027-01-25',
      'approvedOn': null,
      'decisionNote': 'y' * 500,
    };
    final server = FakeServer()
      ..data['/me/room'] = fixture('room_assigned')
      ..data['/me/stays'] = [
        nextStay({'checkInDeadline': '2027-01-18', 'lateCheckIn': late}),
      ];
    await open(tester, server, tab: 'Phòng');
    expect(find.textContaining('yyyy'), findsOneWidget);
    await tapText(tester, 'Xin nhận phòng muộn');
    await tapText(tester, 'Chọn ngày đến');
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.text('Ngày đến: 19/01/2027'), findsOneWidget);
  });
}
