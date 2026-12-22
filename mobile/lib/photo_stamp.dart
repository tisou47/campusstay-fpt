/// What makes a record photo evidence: who, where, what and when are burnt into the pixels, then hashed (spec 4.5).
library;

import 'dart:math';
import 'dart:typed_data';

import 'package:crypto/crypto.dart' as crypto;
import 'package:image/image.dart' as img;

import 'format.dart';

typedef StampJob = ({Uint8List jpeg, List<String> lines});
typedef StampedPhoto = ({Uint8List bytes, String sha256});

const _longEdge = 1920;
const _margin = 12;
const _lineHeight = 32;

/// Slow: run it through `compute`. Throws an [Exception] when the input is not a JPEG.
StampedPhoto stampPhoto(StampJob job) {
  var photo = img.decodeJpg(job.jpeg); // also turns the picture the way its EXIF says
  if (photo == null) throw const FormatException('Không đọc được ảnh');
  if (max(photo.width, photo.height) > _longEdge) {
    photo = photo.width >= photo.height
        ? img.copyResize(photo, width: _longEdge, interpolation: img.Interpolation.linear)
        : img.copyResize(photo, height: _longEdge, interpolation: img.Interpolation.linear);
  }
  final width = photo.width;
  final lines = [for (final line in job.lines) ..._fit(line, width - 2 * _margin)];
  final top = photo.height - lines.length * _lineHeight - 2 * _margin;
  img.fillRect(photo, x1: 0, y1: top, x2: width - 1, y2: photo.height - 1, color: img.ColorRgb8(0, 0, 0));
  for (final (i, line) in lines.indexed) {
    img.drawString(
      photo,
      line,
      font: img.arial24,
      x: _margin,
      y: top + _margin + i * _lineHeight,
      color: img.ColorRgb8(255, 255, 255),
    );
  }
  photo.exif = img.ExifData(); // where and with which phone it was taken is nobody's business
  final bytes = img.encodeJpg(photo, quality: 85);
  return (bytes: bytes, sha256: crypto.sha256.convert(bytes).toString());
}

/// The built-in font has no Vietnamese letters, so nothing here may have any.
List<String> stampLines({
  required String studentCode,
  required String room,
  required String? itemCode,
  required DateTime now,
  required String kind,
  required String token,
}) => [
  ['MSSV $studentCode', 'PHONG ${withoutAccents(room)}', itemCode ?? 'TOAN CANH'].join(_gap),
  [
    formatVn(now),
    switch (kind) {
      'CHECK_OUT' => 'TRA PHONG',
      'MAINTENANCE' => 'SUA CHUA',
      _ => 'NHAN PHONG',
    },
  ].join(_gap),
  token,
];

const _gap = '   ';

/// [line] cut between its parts into as many lines as a narrow photo needs.
List<String> _fit(String line, int width) {
  final out = <String>[];
  for (final part in line.split(_gap)) {
    final longer = out.isEmpty ? part : '${out.last}$_gap$part';
    if (out.isNotEmpty && _widthOf(longer) <= width) {
      out.last = longer;
    } else {
      out.add(part);
    }
  }
  return out;
}

int _widthOf(String s) => s.codeUnits.fold(0, (sum, c) => sum + (img.arial24.characters[c]?.xAdvance ?? 0));
