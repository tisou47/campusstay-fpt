// Google also offers installation IDs, but one may stay the same for the next student on this phone.
// shortcut: registration tokens are deprecated, move to installation IDs when firebase_messaging drops them
// ignore_for_file: deprecated_member_use
import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'session.dart';

/// Firebase Cloud Messaging on this phone. Android shows the messages itself unless the app is open on screen.
class Push {
  Push._();

  /// Null when Firebase does not start: the app works without it.
  static Future<Push?> start() async {
    try {
      await Firebase.initializeApp();
      return Push._();
    } catch (_) {
      return null;
    }
  }

  /// A message came while the app was open on screen.
  Stream<void> get received => FirebaseMessaging.onMessage;

  /// A tap on a message brought the running app back.
  Stream<void> get opened => FirebaseMessaging.onMessageOpenedApp;

  Stream<void> get renewed => FirebaseMessaging.instance.onTokenRefresh;

  /// Whether a tap on a message started the app; true only once.
  Future<bool> openedApp() async => await FirebaseMessaging.instance.getInitialMessage() != null;

  /// Asks to show notifications (Android 13 and later).
  Future<void> ask() => FirebaseMessaging.instance.requestPermission();

  Future<String?> token() => FirebaseMessaging.instance.getToken();

  Future<void> forget() => FirebaseMessaging.instance.deleteToken();

  /// Takes this app's messages off the phone's notification list.
  Future<void> clearTray() => const MethodChannel('campusstay/notifications').invokeMethod('clear');
}

/// Keeps this phone's token with the student logged in, and kills it when nobody is,
/// along with the messages the last student left on the phone. Every failure is tried again
/// the next time the app is opened.
class PushRegistration {
  PushRegistration(this._push, this._session) {
    _session.addListener(_sync);
    _lifecycle = AppLifecycleListener(onShow: _sync);
    _renewed = _push.renewed.listen((_) => _sync());
    _sync();
  }

  final Push _push;
  final Session _session;
  late final AppLifecycleListener _lifecycle;
  late final StreamSubscription<void> _renewed;

  /// One at a time: a late "forget" must not kill the token of the next login.
  Future<void> _last = Future.value();

  void _sync() => _last = _last.then((_) => _run());

  Future<void> _run() async {
    try {
      if (_session.token == null) {
        try {
          await _push.forget();
        } finally {
          await _push.clearTray();
        }
      } else if (await _push.token() case final token?) {
        await _session.api.send('PUT', '/me/devices', {'token': token});
      }
    } catch (_) {
      // The bell in the app still has everything.
    }
  }

  void dispose() {
    _session.removeListener(_sync);
    _lifecycle.dispose();
    _renewed.cancel();
  }
}
