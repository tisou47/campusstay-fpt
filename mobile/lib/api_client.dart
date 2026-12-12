import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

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
    final request = http.Request(method, _url(path));
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.bodyBytes = utf8.encode(jsonEncode(body));
    }
    return _json(await _answer(request));
  }

  /// Sends one photo with its [fields]; a slow phone network gets longer than other calls.
  Future<dynamic> upload(String path, {required Uint8List file, required Map<String, String> fields}) async {
    final request = http.MultipartRequest('POST', _url(path))
      ..fields.addAll(fields)
      ..files.add(http.MultipartFile.fromBytes('file', file, filename: 'photo.jpg'));
    return _json(await _answer(request, const Duration(seconds: 60)));
  }

  /// A file, such as a record photo: these need the login too.
  Future<Uint8List> bytes(String path) async => (await _answer(http.Request('GET', _url(path)))).bodyBytes;

  Uri _url(String path) => Uri.parse('$base/api/v1$path');

  /// The successful answer, or an [ApiException].
  Future<http.Response> _answer(http.BaseRequest request, [Duration limit = const Duration(seconds: 15)]) async {
    final sentToken = token();
    if (sentToken != null) request.headers['Authorization'] = 'Bearer $sentToken';

    final http.Response response;
    try {
      response = await _exchange(request).timeout(limit);
    } on Exception catch (e) {
      if (e is! TimeoutException && e is! http.ClientException && e is! IOException) rethrow;
      throw const ApiException('NETWORK', 'Không kết nối được máy chủ');
    }

    final status = response.statusCode;
    if (status >= 200 && status < 300) return response;
    // Without a token a 401 is just "wrong code"; one for an older token says nothing about the current login.
    if (status == 401 && sentToken != null && token() == sentToken) onSessionLost();
    if (_decode(response) case {'code': final String code, 'message': final String message}) {
      throw ApiException(code, message, status: status);
    }
    if (status == 429) {
      throw const ApiException('TOO_MANY_REQUESTS', 'Bạn thao tác quá nhanh, hãy thử lại sau một phút', status: 429);
    }
    throw ApiException.unreadable(status: status);
  }

  static dynamic _json(http.Response response) {
    if (response.bodyBytes.isEmpty) return null;
    return _decode(response) ?? (throw ApiException.unreadable(status: response.statusCode));
  }

  Future<http.Response> _exchange(http.BaseRequest request) async =>
      http.Response.fromStream(await _http.send(request));

  /// Always UTF-8: `response.body` falls back to Latin-1 when the header names no charset. Null when not JSON.
  static Object? _decode(http.Response response) {
    try {
      return jsonDecode(utf8.decode(response.bodyBytes));
    } on FormatException {
      return null;
    }
  }
}
