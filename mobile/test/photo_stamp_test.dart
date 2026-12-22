import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:app/photo_stamp.dart';
import 'package:crypto/crypto.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:image/image.dart' as img;

final _lines = stampLines(
  studentCode: 'AI170016',
  room: 'B-105',
  itemCode: 'CEILING_LIGHT',
  now: DateTime.utc(2026, 11, 3, 13, 15),
  kind: 'CHECK_IN',
  token: '3f9c0a1b2c3d4e5f3f9c0a1b2c3d4e5f',
);

Uint8List _photo(int width, int height) =>
    img.encodeJpg(img.Image(width: width, height: height)..clear(img.ColorRgb8(0, 160, 0)), quality: 95);

img.Image _stamped(Uint8List jpeg, [List<String>? lines]) =>
    img.decodeJpg(stampPhoto((jpeg: jpeg, lines: lines ?? _lines)).bytes)!;

bool _near(img.Pixel p, int r, int g, int b) => (p.r - r).abs() < 30 && (p.g - g).abs() < 30 && (p.b - b).abs() < 30;

void main() {
  test('stampLines: giờ Việt Nam, loại biên bản, mã chụp', () {
    expect(_lines, [
      'MSSV AI170016   PHONG B-105   CEILING_LIGHT',
      '03/11/2026 20:15   NHAN PHONG',
      '3f9c0a1b2c3d4e5f3f9c0a1b2c3d4e5f',
    ]);
  });

  test('stampLines: ảnh sửa chữa ghi SUA CHUA', () {
    final lines = stampLines(
      studentCode: 'AI170016',
      room: 'B-105',
      itemCode: null,
      now: DateTime.utc(2026, 11, 3, 13, 15),
      kind: 'MAINTENANCE',
      token: 'x',
    );
    expect(lines[1], '03/11/2026 20:15   SUA CHUA');
  });

  test('stampLines: ảnh toàn cảnh, trả phòng, tên phòng có dấu', () {
    final lines = stampLines(
      studentCode: 'AI170016',
      room: 'Đống Đa-105',
      itemCode: null,
      now: DateTime.utc(2026, 11, 3, 13, 15),
      kind: 'CHECK_OUT',
      token: 'x',
    );
    expect(lines[0], 'MSSV AI170016   PHONG Dong Da-105   TOAN CANH');
    expect(lines[1], '03/11/2026 20:15   TRA PHONG');
  });

  test('dải đen chữ trắng ở cạnh dưới, phần trên giữ nguyên', () {
    final out = _stamped(_photo(1080, 1920));
    expect((out.width, out.height), (1080, 1920));
    expect(_near(out.getPixel(5, 1915), 0, 0, 0), isTrue);
    expect(_near(out.getPixel(1075, 1915), 0, 0, 0), isTrue);
    expect(_near(out.getPixel(540, 1700), 0, 160, 0), isTrue);
    expect(_near(out.getPixel(540, 5), 0, 160, 0), isTrue);
    var white = 0;
    for (var y = 1800; y < 1920; y++) {
      for (var x = 0; x < 1080; x++) {
        if (_near(out.getPixel(x, y), 255, 255, 255)) white++;
      }
    }
    expect(white, greaterThan(500));
  });

  test('ảnh chụp xoay máy ra đúng chiều, không còn EXIF', () {
    final source = File('test/rotated.jpg').readAsBytesSync();
    expect(latin1.decode(source), contains('TestPhone')); // the fixture does carry EXIF
    final bytes = stampPhoto((jpeg: source, lines: ['x'])).bytes;
    final out = img.decodeJpg(bytes)!;
    expect((out.width, out.height), (300, 400));
    expect(_near(out.getPixel(150, 50), 255, 0, 0), isTrue); // the left half, now on top
    expect(_near(out.getPixel(150, 300), 0, 0, 255), isTrue);
    expect(out.exif.isEmpty, isTrue);
    expect(latin1.decode(bytes), isNot(contains('Exif')));
    expect(latin1.decode(bytes), isNot(contains('TestPhone')));
  });

  test('thu cạnh dài về 1.920, không phóng ảnh nhỏ', () {
    final wide = _stamped(_photo(4000, 2000));
    expect((wide.width, wide.height), (1920, 960));
    final tall = _stamped(_photo(2000, 4000));
    expect((tall.width, tall.height), (960, 1920));
    final small = _stamped(_photo(1280, 720));
    expect((small.width, small.height), (1280, 720));
  });

  test('sha256 là băm của đúng các byte gửi đi', () {
    expect(
      sha256.convert(utf8.encode('abc')).toString(),
      'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad',
    );
    final out = stampPhoto((jpeg: _photo(400, 300), lines: _lines));
    expect(out.sha256, sha256.convert(out.bytes).toString());
    expect(out.sha256, matches(RegExp(r'^[0-9a-f]{64}$')));
  });

  for (final width in [1080, 720]) {
    test('dòng dài nhất không tràn ảnh rộng $width', () {
      final out = _stamped(
        _photo(width, 1280),
        stampLines(
          studentCode: 'WW17001600',
          room: 'WWWW-10500',
          itemCode: 'W' * 30,
          now: DateTime.utc(2026, 11, 3, 13, 15),
          kind: 'CHECK_OUT',
          token: 'e' * 32,
        ),
      );
      // The last columns of the whole image have no text in them.
      for (var y = 0; y < out.height; y++) {
        for (var x = width - 8; x < width; x++) {
          expect(out.getPixel(x, y).r, lessThan(60), reason: '$x,$y');
        }
      }
    });
  }

  test('không phải ảnh thì báo lỗi', () {
    expect(() => stampPhoto((jpeg: Uint8List.fromList([1, 2, 3]), lines: _lines)), throwsException);
  });
}
