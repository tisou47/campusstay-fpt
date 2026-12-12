import 'package:app/models.dart';
import 'package:app/record_draft.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support.dart';

void main() {
  late Catalog catalog;
  setUp(() => catalog = Catalog.fromJson(fixture('catalog')));

  RecordDraft complete() {
    final draft = RecordDraft(34, 'CHECK_IN')..overview.addAll(['o1', 'o2']);
    for (final i in catalog.items) {
      draft.item(i.code).condition = 'OK';
    }
    return draft;
  }

  ItemDraft broken(RecordDraft draft, String code) => draft.item(code)
    ..condition = 'DAMAGED'
    ..note = 'Vỡ'
    ..photoIds.add('p-$code');

  group('còn thiếu gì', () {
    test('đủ thì rỗng', () {
      expect(complete().missing(catalog), isEmpty);
      final draft = complete();
      broken(draft, 'DESK');
      expect(draft.missing(catalog), isEmpty);
    });

    test('mục chưa chọn', () {
      final draft = complete();
      draft.item('BED').condition = null;
      draft.item('DESK').condition = null;
      expect(draft.missing(catalog), ['Còn 2 mục chưa chọn tình trạng: Giường, Bàn học']);
    });

    test('mục hỏng thiếu ghi chú (kể cả chỉ có khoảng trắng) và thiếu ảnh', () {
      final draft = complete();
      broken(draft, 'DESK').note = '  \n ';
      expect(draft.missing(catalog), ['Bàn học: cần ghi chú']);
      draft.item('DESK')
        ..note = 'Vỡ'
        ..photoIds.clear()
        ..condition = 'MISSING';
      expect(draft.missing(catalog), ['Bàn học: cần ảnh']);
    });

    test('ảnh toàn cảnh', () {
      final draft = complete()..overview.removeLast();
      expect(draft.missing(catalog), ['Cần thêm 1 ảnh toàn cảnh']);
    });

    test('quá nhiều ảnh; ảnh của mục đã đổi lại thành Tốt không tính', () {
      final draft = complete();
      broken(draft, 'DESK').photoIds.addAll([for (var i = 0; i < 22; i++) 'x$i']);
      expect(draft.missing(catalog), isEmpty); // 23 + 2 = 25
      draft.overview.add('o3');
      expect(draft.missing(catalog), ['Có 26 ảnh, tối đa 25: hãy bỏ bớt 1 ảnh']);
      draft.item('DESK').condition = 'OK';
      expect(draft.missing(catalog), isEmpty);
    });
  });

  test('thân yêu cầu đúng như backend cần', () {
    final draft = RecordDraft(34, 'CHECK_IN')..overview.add('o1');
    draft.item('BED').condition = 'OK';
    broken(draft, 'DESK').note = ' Vỡ ';
    broken(draft, 'DOOR').condition = 'OK'; // changed their mind: no note, no photo
    expect(draft.toJson(), {
      'items': [
        {'code': 'BED', 'condition': 'OK'},
        {
          'code': 'DESK',
          'condition': 'DAMAGED',
          'note': 'Vỡ',
          'photoIds': ['p-DESK'],
        },
        {'code': 'DOOR', 'condition': 'OK'},
      ],
      'overviewPhotoIds': ['o1'],
    });
  });

  group('lưu trên máy', () {
    late MemoryStorage storage;
    late DraftBox box;
    setUp(() => box = DraftBox(storage = MemoryStorage()));

    test('lưu rồi đọc lại bằng nhau', () async {
      final draft = complete();
      broken(draft, 'DESK');
      await box.write(draft);
      final back = await box.read(34, 'CHECK_IN', catalog);
      expect(back.toJson(), draft.toJson());
      expect(back.missing(catalog), isEmpty);
    });

    test('sai đơn hoặc sai loại thì như chưa có, nháp cũ vẫn còn', () async {
      await box.write(complete());
      expect((await box.read(35, 'CHECK_IN', catalog)).items, isEmpty);
      final other = await box.read(34, 'CHECK_OUT', catalog);
      expect((other.bookingId, other.kind, other.items.length), (34, 'CHECK_OUT', 0));
      expect((await box.read(34, 'CHECK_IN', catalog)).items, isNotEmpty);
    });

    test('nội dung hỏng hoặc kho hỏng thì bỏ qua', () async {
      for (final bad in ['{', '[]', '{"bookingId":34,"kind":"CHECK_IN","items":[],"overview":3}']) {
        storage.values['record_draft'] = bad;
        expect((await box.read(34, 'CHECK_IN', catalog)).items, isEmpty);
      }
      storage.broken = true;
      expect((await box.read(34, 'CHECK_IN', catalog)).items, isEmpty);
      await box.write(complete()); // does not throw
      await box.clear();
    });

    test('danh mục đã đổi: mục không còn thì bỏ, mục mới là chưa chọn', () async {
      await box.write(complete()..item('OLD_ITEM').condition = 'OK');
      final json = fixture('catalog');
      (json['items'] as List).add({
        'code': 'FAN',
        'name': 'Quạt',
        'category': 'Thiết bị',
        'scope': 'SHARED',
        'damagePrice': 1,
      });
      final changed = Catalog.fromJson(json);
      final back = await box.read(34, 'CHECK_IN', changed);
      expect(back.items.keys, isNot(contains('OLD_ITEM')));
      expect(back.missing(changed), ['Còn 1 mục chưa chọn tình trạng: Quạt']);
    });

    test('xóa', () async {
      await box.write(complete());
      await box.clear();
      expect(storage.values, isEmpty);
    });
  });
}
