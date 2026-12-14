import 'package:app/boot_clock.dart';
import 'package:flutter_test/flutter_test.dart';

/// On Linux (CI) this runs the same call as on Android; elsewhere, the Stopwatch that stands in for it.
void main() {
  test('đồng hồ thật trôi đúng nhịp', () async {
    final elapsed = startBootTimer();
    final check = Stopwatch()..start();
    await Future<void>.delayed(const Duration(milliseconds: 50));
    expect((elapsed() - check.elapsed).inMilliseconds.abs(), lessThan(20));
  });
}
