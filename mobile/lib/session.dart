import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;

import 'api_client.dart';
import 'record_draft.dart';

const _key = 'token';

/// The login on this phone. Only the server decides when it ends (a 401), never the phone's clock.
class Session extends ChangeNotifier {
  Session({required this._storage, required http.Client client, required String base}) {
    api = ApiClient(
      client,
      base: base,
      token: () => _token,
      onSessionLost: () => logout(notice: 'Phiên đăng nhập đã hết'),
    );
  }

  final FlutterSecureStorage _storage;
  late final ApiClient api;
  late final drafts = DraftBox(_storage);

  String? _token;
  String? get token => _token;

  /// Why the user is back at the login screen, if it was not their choice.
  String? notice;

  Future<void> load() async {
    try {
      _token = await _storage.read(key: _key);
    } catch (_) {
      // Android's key store can be unreadable after a restore: ask for a login instead of failing at start.
      _token = null;
    }
  }

  Future<void> requestOtp(String studentCode) => api.send('POST', '/auth/otp/request', {'studentCode': studentCode});

  Future<void> verifyOtp(String studentCode, String code) async {
    final json = await api.send('POST', '/auth/otp/verify', {'studentCode': studentCode, 'code': code, 'app': true});
    _token = json['accessToken'] as String;
    notice = null;
    notifyListeners();
    try {
      await _storage.write(key: _key, value: _token);
    } catch (_) {
      // Still logged in until the app closes.
    }
  }

  Future<void> logout({String? notice}) async {
    _token = null;
    this.notice = notice;
    notifyListeners();
    try {
      await _storage.delete(key: _key);
    } catch (_) {
      // An unreadable store reads as logged out anyway.
    }
    await drafts.clear();
  }
}
