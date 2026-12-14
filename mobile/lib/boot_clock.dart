import 'dart:ffi';
import 'dart:io';

/// `struct timespec`: both fields are C longs on 32 and 64-bit Android.
final class _Timespec extends Struct {
  @Long()
  external int seconds;
  @Long()
  external int nanoseconds;
}

const _clockBoottime = 7;

/// Time since the phone started, deep sleep included. Dart's [Stopwatch] stops while the phone sleeps, which would give
/// a countdown more time than there is. Null where the system has no such clock.
final Duration Function()? _sinceBoot = _open();

Duration Function()? _open() {
  if (!Platform.isAndroid && !Platform.isLinux) return null;
  try {
    final libc = DynamicLibrary.process();
    final read = libc.lookupFunction<Int Function(Int, Pointer<_Timespec>), int Function(int, Pointer<_Timespec>)>(
      'clock_gettime',
    );
    final allocate = libc.lookupFunction<Pointer<Void> Function(Size), Pointer<Void> Function(int)>('malloc');
    final time = allocate(sizeOf<_Timespec>()).cast<_Timespec>(); // one for the life of the app
    if (time == nullptr || read(_clockBoottime, time) != 0) return null;
    return () {
      read(_clockBoottime, time);
      return Duration(seconds: time.ref.seconds, microseconds: time.ref.nanoseconds ~/ 1000);
    };
  } on ArgumentError {
    return null; // no such function on this phone
  }
}

/// Starts counting; the result says how long ago that was.
Duration Function() startBootTimer() {
  final sinceBoot = _sinceBoot;
  if (sinceBoot == null) {
    final watch = Stopwatch()..start();
    return () => watch.elapsed;
  }
  final start = sinceBoot();
  return () => sinceBoot() - start;
}
