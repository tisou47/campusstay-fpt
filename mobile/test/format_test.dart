import 'package:app/format.dart';
import 'package:flutter_test/flutter_test.dart';

class _Elapsed extends Fake implements Stopwatch {
  @override
  void start() {}

  @override
  Duration elapsed = Duration.zero;
}

void main() {
  test('tiền', () {
    expect(formatVnd(1000000), '1.000.000 ₫');
    expect(formatVnd(0), '0 ₫');
    expect(formatVnd(2500000.0), '2.500.000 ₫');
  });

  test('đếm ngược', () {
    expect(formatCountdown(const Duration(days: 2, hours: 3, minutes: 4, seconds: 5)), '2 ngày 03:04:05');
    expect(formatCountdown(const Duration(hours: 1, seconds: 1)), '01:00:01');
    expect(formatCountdown(Duration.zero), 'đã hết');
    expect(formatCountdown(const Duration(seconds: -5)), 'đã hết');
  });

  test('giờ Việt Nam, dù máy ở múi giờ nào', () {
    final utc = DateTime.parse('2026-12-11T22:31:38Z');
    expect(formatVn(utc), '12/12/2026 05:31');
    expect(formatVn(utc.toLocal()), '12/12/2026 05:31');
  });

  test('ngày', () => expect(formatDate('2026-11-03'), '03/11/2026'));

  test('giờ máy chủ trôi theo đồng hồ bấm giờ, không theo giờ điện thoại', () {
    final watch = _Elapsed();
    newStopwatch = () => watch;
    addTearDown(() => newStopwatch = Stopwatch.new);
    final clock = ServerClock(DateTime.parse('2030-01-01T00:00:00Z'));
    expect(clock.now, DateTime.utc(2030));
    watch.elapsed = const Duration(minutes: 5);
    expect(clock.now, DateTime.utc(2030, 1, 1, 0, 5));
  });
}
