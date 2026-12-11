import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;

/// Every failed call: [message] is ready to show, in Vietnamese. [status] is null when no answer came back.
class ApiException implements Exception {
  const ApiException(this.code, this.message, {this.status});

  const ApiException.unreadable({this.status}) : code = 'UNREADABLE', message = 'Máy chủ đang bận, hãy thử lại';

  final int? status;
  final String code;
  final String message;

  @override
  String toString() => 'ApiException($status, $code)';
}

/// Calls the backend. Never sends a request twice: a write that got no answer may still have happened.
class ApiClient {
  ApiClient(this._http, {required this.base, required this.token, required this.onSessionLost});

  final http.Client _http;
  final String base;
  final String? Function() token;
  final void Function() onSessionLost;

  Future<dynamic> get(String path) => send('GET', path);

  /// The decoded JSON body, or null for an empty answer (204).
  Future<dynamic> send(String method, String path, [Object? body]) async {
    final sentToken = token();
    final request = http.Request(method, Uri.parse('$base/api/v1$path'));
    if (sentToken != null) request.headers['Authorization'] = 'Bearer $sentToken';
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.bodyBytes = utf8.encode(jsonEncode(body));
    }

    final http.Response response;
    try {
      response = await _exchange(request).timeout(const Duration(seconds: 15));
    } on Exception catch (e) {
      if (e is! TimeoutException && e is! http.ClientException && e is! IOException) rethrow;
      throw const ApiException('NETWORK', 'Không kết nối được máy chủ');
    }

    final status = response.statusCode;
    if (status >= 200 && status < 300) {
      if (response.bodyBytes.isEmpty) return null;
      final json = _decode(response);
      if (json == null) throw ApiException.unreadable(status: status);
      return json;
    }
    // A 401 from the code check is "wrong code". One for an older token says nothing about the current login.
    if (status == 401 && path != '/auth/otp/verify' && token() == sentToken) onSessionLost();
    if (_decode(response) case {'code': final String code, 'message': final String message}) {
      throw ApiException(code, message, status: status);
    }
    if (status == 429) {
      throw const ApiException('TOO_MANY_REQUESTS', 'Bạn thao tác quá nhanh, hãy thử lại sau một phút', status: 429);
    }
    throw ApiException.unreadable(status: status);
  }

  Future<http.Response> _exchange(http.Request request) async => http.Response.fromStream(await _http.send(request));

  /// Always UTF-8: `response.body` falls back to Latin-1 when the header names no charset. Null when not JSON.
  static Object? _decode(http.Response response) {
    try {
      return jsonDecode(utf8.decode(response.bodyBytes));
    } on FormatException {
      return null;
    }
  }
}
