import 'package:flutter/foundation.dart';
import 'package:intl/intl.dart';

import 'boot_clock.dart';

final _number = NumberFormat.decimalPattern('vi');
final _dateTime = DateFormat('dd/MM/yyyy HH:mm');

/// 1000000 → "1.000.000 ₫"
String formatVnd(num amount) => '${_number.format(amount)} ₫';

/// 21.6 → "21,6"
String formatNumber(num value) => _number.format(value);

/// Vietnam time whatever the phone's time zone: "12/12/2026 05:31". Vietnam has no daylight saving time.
String formatVn(DateTime time) => _dateTime.format(time.toUtc().add(const Duration(hours: 7)));

/// "2026-11-03" → "03/11/2026"
String formatDate(String isoDate) => isoDate.split('-').reversed.join('/');

/// "2 ngày 03:04:05"; zero or less → "đã hết".
String formatCountdown(Duration left) {
  if (left <= Duration.zero) return 'đã hết';
  String pad(int n) => n.toString().padLeft(2, '0');
  final hms = '${pad(left.inHours % 24)}:${pad(left.inMinutes % 60)}:${pad(left.inSeconds % 60)}';
  return left.inDays > 0 ? '${left.inDays} ngày $hms' : hms;
}

@visibleForTesting
Duration Function() Function() startTimer = startBootTimer;

/// The server's (business) time, carried forward by the time since the phone started: changing the phone's clock changes
/// nothing, and the time the phone sleeps counts.
class ServerClock {
  ServerClock(this._serverNow) : _sinceThen = startTimer();

  final DateTime _serverNow;
  final Duration Function() _sinceThen;

  DateTime get now => _serverNow.add(_sinceThen());
}

const _accents = {
  'a': 'àáảãạăằắẳẵặâầấẩẫậ',
  'd': 'đ',
  'e': 'èéẻẽẹêềếểễệ',
  'i': 'ìíỉĩị',
  'o': 'òóỏõọôồốổỗộơờớởỡợ',
  'u': 'ùúủũụưừứửữự',
  'y': 'ỳýỷỹỵ',
};

/// "Đống Đa" → "Dong Da"
String withoutAccents(String s) {
  for (final MapEntry(key: plain, value: accented) in _accents.entries) {
    s = s
        .replaceAll(RegExp('[$accented]'), plain)
        .replaceAll(RegExp('[${accented.toUpperCase()}]'), plain.toUpperCase());
  }
  return s;
}
