import 'dart:async';
import 'dart:io';

import 'package:camera_platform_interface/camera_platform_interface.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'support.dart';

/// A back camera whose every picture is test/rotated.jpg.
class FakeCamera extends CameraPlatform {
  FakeCamera(this.folder);

  final Directory folder;
  final log = <String>[];
  final files = <String>[];
  bool denied = false;

  /// Until it completes, a camera being closed still holds the phone's camera.
  Completer<void>? closing;

  @override
  Future<List<CameraDescription>> availableCameras() async => const [
    CameraDescription(name: 'front', lensDirection: CameraLensDirection.front, sensorOrientation: 0),
    CameraDescription(name: 'back', lensDirection: CameraLensDirection.back, sensorOrientation: 0),
  ];

  @override
  Future<int> createCameraWithSettings(CameraDescription camera, MediaSettings settings) async {
    if (denied) throw PlatformException(code: 'CameraAccessDenied');
    log.add('open ${camera.name}${settings.enableAudio ? ' with sound' : ''}');
    return 1;
  }

  @override
  Future<void> initializeCamera(int id, {ImageFormatGroup imageFormatGroup = ImageFormatGroup.unknown}) async {}

  @override
  Stream<CameraInitializedEvent> onCameraInitialized(int id) =>
      Stream.value(CameraInitializedEvent(id, 1920, 1080, ExposureMode.auto, false, FocusMode.auto, false));

  @override
  Stream<CameraErrorEvent> onCameraError(int id) => StreamController<CameraErrorEvent>().stream;

  @override
  Stream<DeviceOrientationChangedEvent> onDeviceOrientationChanged() => const Stream.empty();

  @override
  Future<void> setFlashMode(int id, FlashMode mode) async {}

  @override
  Widget buildPreview(int id) => const SizedBox.expand();

  @override
  Future<XFile> takePicture(int id) async {
    final path = '${folder.path}/${files.length}.jpg';
    File('test/rotated.jpg').copySync(path);
    files.add(path);
    return XFile(path);
  }

  @override
  Future<void> dispose(int id) async {
    log.add('close');
    await closing?.future;
  }
}

void main() {
  late FakeServer server;
  late FakeCamera camera;
  late http.Response Function() onUpload;

  Iterable<http.Request> sent(String path) => server.writes.where((r) => FakeServer.path(r) == path);

  setUp(() {
    final folder = Directory.systemTemp.createTempSync('camera_test');
    addTearDown(() => folder.deleteSync(recursive: true));
    CameraPlatform.instance = camera = FakeCamera(folder);
    server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = [
        stay({'reportDueAt': '2026-12-10T03:00:00Z'}),
      ]
      ..data['/me/bookings/16/inspections'] = []
      ..data['/files/p1'] = http.Response.bytes(File('test/rotated.jpg').readAsBytesSync(), 200);
    onUpload = () => jsonResponse({'id': 'p1'}, 201);
    server.onWrite = (r) => FakeServer.path(r) == '/me/capture-tokens'
        ? jsonResponse({'token': 'a' * 32, 'expiresAt': '2099-01-01T00:00:00Z'}, 201)
        : onUpload();
  });

  Future<void> openCamera(WidgetTester tester) async {
    await openApp(tester, server, tab: 'Phòng');
    await tapText(tester, 'Lập biên bản nhận phòng');
    await tapText(tester, 'Chụp ảnh toàn cảnh');
  }

  /// Files and the stamping isolate need real time.
  Future<void> shoot(WidgetTester tester) async {
    await tester.tap(find.text('Chụp'));
    for (var i = 0; i < 200; i++) {
      await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 25)));
      await tester.pump();
      if (find.byType(LinearProgressIndicator).evaluate().isEmpty) return;
    }
    fail('Màn camera bận mãi');
  }

  testWidgets('chụp, in dấu, tải lên, quay về biên bản; file tạm bị xóa', (tester) async {
    await openCamera(tester);
    expect(camera.log, ['open back']);
    await shoot(tester);
    expect(File(camera.files.single).existsSync(), isFalse);
    expect(sent('/me/photos'), isEmpty);
    await tapText(tester, 'Dùng ảnh này');
    expect(sent('/me/photos'), hasLength(1));
    expect(find.text('Ảnh toàn cảnh phòng (1/2)'), findsOneWidget);
    expect(camera.log, ['open back', 'close']);
  });

  testWidgets('"Chụp lại" trước khi gửi thì dùng lại mã chụp', (tester) async {
    await openCamera(tester);
    await shoot(tester);
    await tapText(tester, 'Chụp lại');
    await shoot(tester);
    expect(sent('/me/capture-tokens'), hasLength(1));
  });

  testWidgets('mất mạng lúc tải: giữ ảnh, thử lại được', (tester) async {
    await openCamera(tester);
    await shoot(tester);
    server.down = true;
    await tapText(tester, 'Dùng ảnh này');
    expect(find.textContaining('Ảnh vẫn còn'), findsOneWidget);
    expect(tester.getBottomLeft(find.text('Thử lại')).dy, greaterThan(740)); // the photo keeps the room
    server.down = false;
    await tapText(tester, 'Thử lại');
    expect(find.text('Ảnh toàn cảnh phòng (1/2)'), findsOneWidget);
  });

  testWidgets('mất mạng lúc tải rồi "Chụp lại": mã cũ có thể đã dùng, xin mã mới', (tester) async {
    await openCamera(tester);
    await shoot(tester);
    server.down = true;
    await tapText(tester, 'Dùng ảnh này');
    server.down = false;
    await tapText(tester, 'Chụp lại');
    await shoot(tester);
    expect(sent('/me/capture-tokens'), hasLength(2));
  });

  testWidgets('mã chụp hết hạn sau khi chụp: mời chụp lại, xin mã mới', (tester) async {
    onUpload = () => jsonResponse({'code': 'CAPTURE_TOKEN_INVALID', 'message': 'Mã chụp không hợp lệ'}, 422);
    await openCamera(tester);
    await shoot(tester);
    await tapText(tester, 'Dùng ảnh này');
    expect(find.text('Ảnh để quá lâu, hãy chụp lại'), findsOneWidget);
    await shoot(tester);
    expect(sent('/me/capture-tokens'), hasLength(2));
  });

  testWidgets('từ chối quyền: giải thích; cho phép rồi thì mở lại được', (tester) async {
    camera.denied = true;
    await openCamera(tester);
    expect(find.textContaining('Cài đặt của máy'), findsOneWidget);
    expect(find.textContaining('quầy KTX'), findsOneWidget);
    camera.denied = false;
    await tapText(tester, 'Mở lại camera');
    expect(find.text('Chụp'), findsOneWidget);
  });

  testWidgets('rời app thì trả camera, quay lại thì mở lại; hỏi quyền (inactive) thì không', (tester) async {
    await openCamera(tester);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    await tester.pump();
    expect(camera.log, ['open back']);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.hidden);
    await tester.pump();
    expect(camera.log, ['open back', 'close']);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(camera.log, ['open back', 'close', 'open back']);
    expect(find.text('Chụp'), findsOneWidget);
  });

  testWidgets('chưa tải được hồ sơ: báo lỗi, không kẹt', (tester) async {
    server.data['/me/profile'] = null;
    await openCamera(tester);
    await shoot(tester);
    expect(find.textContaining('hãy thử lại'), findsOneWidget);
    server.data['/me/profile'] = fixture('profile');
    await shoot(tester);
    expect(find.text('Dùng ảnh này'), findsOneWidget);
  });

  testWidgets('bấm chụp ảnh tiếp ngay: camera mới chờ camera cũ đóng xong', (tester) async {
    camera.closing = Completer();
    await openCamera(tester);
    await tester.tap(find.byType(BackButton));
    await tester.pump();
    expect(camera.log, ['open back', 'close']); // released at once, not after the transition
    await tester.pumpAndSettle();
    await tester.tap(find.text('Chụp ảnh toàn cảnh'));
    await tester.pump(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
    expect(camera.log, ['open back', 'close']);
    camera.closing!.complete();
    await tester.pumpAndSettle();
    expect(camera.log, ['open back', 'close', 'open back']);
  });

  testWidgets('đơn đã đổi trạng thái lúc đang làm: rời biểu mẫu', (tester) async {
    await openCamera(tester);
    server
      ..data['/me/stays'] = [
        stay({'status': 'TRANSFERRED'}),
      ]
      ..onWrite = (_) => jsonResponse({'code': 'INVALID_STATE', 'message': 'Không thực hiện được'}, 409);
    await tester.tap(find.text('Chụp'));
    await tester.pumpAndSettle();
    expect(find.text('Đơn ở này không còn nhận biên bản nữa'), findsOneWidget);
    expect(find.text('Nộp biên bản'), findsNothing);
  });
}
