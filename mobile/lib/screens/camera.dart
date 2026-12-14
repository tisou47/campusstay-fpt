import 'dart:async';
import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/foundation.dart';
import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../models.dart';
import '../photo_stamp.dart';
import '../student_store.dart';
import '../widgets.dart';

/// Takes one record photo and uploads it: its id, or null when the student went back without one. [itemCode] is null
/// for a photo of the whole room.
typedef TakePhoto = Future<String?> Function(
  BuildContext context,
  StudentStore store, {
  required MyStay stay,
  required String kind,
  String? itemCode,
});

/// Tests put their own camera here: the plugin needs a real phone.
TakePhoto takePhoto = openCamera;

Future<String?> openCamera(
  BuildContext context,
  StudentStore store, {
  required MyStay stay,
  required String kind,
  String? itemCode,
}) => Navigator.push(
  context,
  MaterialPageRoute<String>(
    builder: (_) => _CameraScreen(store, stay: stay, kind: kind, itemCode: itemCode),
  ),
);

/// The only way a photo gets into a record: the back camera, the stamp, then the upload. There is no gallery button,
/// and the photo is never written to the gallery.
class _CameraScreen extends StatefulWidget {
  const _CameraScreen(this.store, {required this.stay, required this.kind, required this.itemCode});

  final StudentStore store;
  final MyStay stay;
  final String kind;
  final String? itemCode;

  @override
  State<_CameraScreen> createState() => _CameraScreenState();
}

/// Done when the last camera used is closed. Closing one releases every camera of the app, so a new one waits for it.
Future<void> _closed = Future.value();

class _CameraScreenState extends State<_CameraScreen> with WidgetsBindingObserver {
  CameraController? _camera;
  bool _opening = false;
  bool _background = false;
  bool _torch = false;
  bool _busy = false;

  CaptureToken? _token;

  /// Stamped and waiting for "Dùng ảnh này".
  StampedPhoto? _shot;

  /// An upload of [_shot] got no clear answer: the server may have stored it already.
  bool _uploadUnsure = false;
  String? _message;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _open();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _release(_camera);
    super.dispose();
  }

  /// Only really leaving the app gives the camera back. The permission question merely makes the app inactive;
  /// reopening on that would ask again and again.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.hidden || state == AppLifecycleState.paused) {
      _background = true;
      _close();
    } else if (state == AppLifecycleState.resumed && _background) {
      _background = false;
      _open();
    }
  }

  void _close() {
    _release(_camera);
    if (_camera != null) setState(() => _camera = null);
  }

  static void _release(CameraController? camera) {
    if (camera != null) _closed = camera.dispose().catchError((_) {});
  }

  Future<void> _open() async {
    if (_opening || _camera != null) return;
    setState(() {
      _opening = true;
      _message = null;
    });
    CameraController? camera;
    String? message;
    try {
      await _closed.timeout(const Duration(seconds: 3), onTimeout: () {}); // rather try than wait forever
      final back = (await availableCameras()).where((c) => c.lensDirection == CameraLensDirection.back).firstOrNull;
      if (back == null) {
        message = 'Máy này không có camera sau. Mang CCCD/thẻ sinh viên tới quầy KTX để được làm hộ.';
      } else {
        camera = CameraController(back, ResolutionPreset.veryHigh, enableAudio: false);
        await camera.initialize();
        await camera.setFlashMode(FlashMode.off);
      }
    } on CameraException catch (e) {
      _release(camera);
      camera = null;
      message = e.code.startsWith('CameraAccess')
          ? 'CampusStay cần camera để chụp ảnh biên bản. Hãy mở Cài đặt của máy → Ứng dụng → CampusStay → Quyền → '
                'Camera → Cho phép, rồi bấm "Mở lại camera". Không tự làm được thì mang CCCD/thẻ sinh viên tới quầy KTX.'
          : 'Không mở được camera. Hãy đóng ứng dụng khác đang dùng camera rồi thử lại.';
    }
    if (!mounted || _background) {
      _release(camera);
      camera = null;
    }
    if (!mounted) return;
    setState(() {
      _opening = false;
      _camera = camera;
      _torch = false;
      _message = message;
    });
  }

  Future<void> _switchTorch() async {
    try {
      await _camera!.setFlashMode(_torch ? FlashMode.off : FlashMode.torch);
      if (mounted) setState(() => _torch = !_torch);
    } on CameraException {
      if (mounted) setState(() => _message = 'Máy này không bật được đèn');
    }
  }

  Future<void> _take() async {
    final camera = _camera!;
    setState(() {
      _busy = true;
      _message = null;
    });
    StampedPhoto? shot;
    String? message;
    try {
      if (widget.store.profile == null || widget.store.serverClock == null) await widget.store.refreshAll();
      final StudentStore(:profile, serverClock: clock) = widget.store;
      if (profile == null || clock == null) {
        throw const ApiException('NOT_LOADED', 'Chưa tải được hồ sơ của bạn, hãy thử lại');
      }
      var token = _token;
      if (token == null || token.expiresAt.difference(clock.now) < const Duration(seconds: 30)) {
        token = _token = await widget.store.captureToken(widget.stay.bookingId, widget.kind);
      }
      final now = clock.now;
      final file = await camera.takePicture();
      final Uint8List jpeg;
      try {
        jpeg = await file.readAsBytes();
      } finally {
        unawaited(File(file.path).delete().then<void>((_) {}, onError: (_) {}));
      }
      shot = await compute(stampPhoto, (
        jpeg: jpeg,
        lines: stampLines(
          studentCode: profile.studentCode,
          room: widget.stay.room,
          itemCode: widget.itemCode,
          now: now,
          kind: widget.kind,
          token: token.token,
        ),
      ));
    } on ApiException catch (e) {
      if (e.code == 'INVALID_STATE' && mounted) {
        // The record was closed, or the stay changed, meanwhile: the form needs to know.
        await widget.store.refreshAll();
        if (!mounted) return;
        showMessage(ScaffoldMessenger.of(context), 'Biên bản này không nhận thêm ảnh nữa');
        if (ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
        return;
      }
      message = e.message;
    } catch (_) {
      // Anything, also an Error from the isolate: the buttons must come back.
      message = 'Không chụp được ảnh, hãy thử lại';
    }
    if (!mounted) return;
    setState(() {
      _busy = false;
      _shot = shot;
      _uploadUnsure = false;
      _message = message;
    });
  }

  Future<void> _use() async {
    setState(() {
      _busy = true;
      _message = null;
    });
    try {
      final id = await widget.store.uploadPhoto(_shot!, _token!.token);
      if (mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context, id);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        switch (e.code) {
          case 'CAPTURE_TOKEN_INVALID':
            _message = _uploadUnsure ? 'Lần gửi trước bị gián đoạn, hãy chụp lại' : 'Ảnh để quá lâu, hãy chụp lại';
            _token = null;
            _shot = null;
          case 'PHOTO_HASH_MISMATCH' || 'INVALID_FILE':
            _message = e.message;
            _shot = null;
          default:
            _uploadUnsure = true;
            _message = '${e.message}. Ảnh vẫn còn, hãy bấm "Thử lại".';
        }
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final shot = _shot;
    final camera = _camera;
    final message = _message;
    return PopScope(
      // At once: by the end of the transition the next camera may be open.
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) _close();
      },
      child: Scaffold(
        appBar: AppBar(title: ScreenTitle(widget.itemCode == null ? 'Chụp toàn cảnh phòng' : 'Chụp ảnh mục hỏng')),
        body: SafeArea(
          child: Column(
            children: [
              Expanded(
                child: shot != null
                    ? Center(
                        child: Image.memory(shot.bytes, fit: BoxFit.contain, semanticLabel: 'Ảnh vừa chụp'),
                      )
                    : camera != null
                    ? Center(child: CameraPreview(camera))
                    : message == null
                    ? const Center(child: CircularProgressIndicator())
                    : const SizedBox(),
              ),
              if (_busy) const LinearProgressIndicator(),
              if (message != null)
                ConstrainedBox(
                  constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * .3),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                    child: Notice(NoticeKind.error, message),
                  ),
                ),
              Padding(
                padding: const EdgeInsets.all(16),
                child: Wrap(
                  alignment: WrapAlignment.center,
                  spacing: 12,
                  runSpacing: 8,
                  children: [
                    if (shot != null) ...[
                      OutlinedButton(
                        onPressed: _busy
                            ? null
                            : () => setState(() {
                                if (_uploadUnsure) _token = null; // may be used up
                                _shot = null;
                                _uploadUnsure = false;
                                _message = null;
                              }),
                        child: const Text('Chụp lại'),
                      ),
                      FilledButton(
                        onPressed: _busy ? null : _use,
                        child: Text(_uploadUnsure ? 'Thử lại' : 'Dùng ảnh này'),
                      ),
                    ] else if (camera != null) ...[
                      OutlinedButton.icon(
                        onPressed: _busy ? null : _switchTorch,
                        icon: Icon(_torch ? Icons.flash_on : Icons.flash_off),
                        label: Text(_torch ? 'Tắt đèn' : 'Bật đèn'),
                      ),
                      FilledButton.icon(
                        onPressed: _busy ? null : _take,
                        icon: const Icon(Icons.camera_alt_outlined),
                        label: const Text('Chụp'),
                      ),
                    ] else if (message != null)
                      FilledButton(onPressed: _open, child: const Text('Mở lại camera')),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
