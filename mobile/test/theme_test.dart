import 'package:app/theme.dart';
import 'package:app/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support.dart';

/// WCAG contrast of two opaque colours.
double contrast(Color a, Color b) {
  final (x, y) = (a.computeLuminance(), b.computeLuminance());
  return ((x > y ? x : y) + 0.05) / ((x > y ? y : x) + 0.05);
}

void main() {
  test('màu theo DESIGN.md', () {
    final theme = appTheme();
    expect(theme.colorScheme.primary, const Color(0xFFB04709));
    expect(theme.colorScheme.onPrimary, Colors.white);
    expect(theme.colorScheme.error, const Color(0xFFB42318));
    expect(theme.scaffoldBackgroundColor, const Color(0xFFFAFAFA));
    expect(theme.textTheme.bodyMedium!.fontFamily, 'BeVietnamPro');
    expect(theme.textTheme.bodyMedium!.fontFamilyFallback, ['BeVietnamProVN']);
  });

  test('chữ đọc được: mọi cặp màu từ 4,5:1', () {
    for (final kind in NoticeKind.values) {
      expect(contrast(kind.foreground, kind.background), greaterThanOrEqualTo(4.5), reason: kind.name);
      expect(contrast(AppColors.text, kind.background), greaterThanOrEqualTo(4.5), reason: kind.name);
    }
    expect(contrast(AppColors.primary, Colors.white), greaterThanOrEqualTo(4.5));
    expect(contrast(AppColors.textSecondary, AppColors.page), greaterThanOrEqualTo(4.5));
  });

  testWidgets('nhãn trạng thái cùng màu với web', (tester) async {
    for (final (code, kind) in [
      ('CANCELLED', NoticeKind.neutral),
      ('EXPIRED', NoticeKind.neutral),
      ('CHECKED_OUT', NoticeKind.neutral),
      ('NO_SHOW', NoticeKind.warning),
      ('OVERPAID', NoticeKind.info),
      ('LATE', NoticeKind.info),
      ('LATE_PAYMENT_HOLD', NoticeKind.info),
      ('ASSIGNED', NoticeKind.info),
      ('OVERSTAY', NoticeKind.error),
      ('PAID', NoticeKind.success),
      ('mã mới sau này', NoticeKind.neutral),
    ]) {
      await tester.pumpWidget(MaterialApp(home: StatusTag('nhãn', code)));
      expect(tester.widget<Text>(find.text('nhãn')).style!.color, kind.foreground, reason: code);
    }
  });

  testWidgets('vùng chạm và tương phản ở bốn tab', (tester) async {
    final semantics = tester.ensureSemantics();
    final server = FakeServer()
      ..data['/me/room'] = fixture('room_checked_in')
      ..data['/me/stays'] = fixture('stays_checked_in')
      ..data['/me/invoices'] = fixture('invoices_unpaid');
    await openApp(tester, server, size: const Size(360, 2400));
    for (final tab in ['Trang chủ', 'Đăng ký', 'Phòng', 'Hóa đơn']) {
      await openTab(tester, tab);
      await expectLater(tester, meetsGuideline(iOSTapTargetGuideline)); // 44 × 44
      await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
      await expectLater(tester, meetsGuideline(textContrastGuideline));
    }
    semantics.dispose();
  });
}
