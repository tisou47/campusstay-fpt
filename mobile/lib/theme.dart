import 'package:material_ui/material_ui.dart';

/// The values of DESIGN.md; change them there first.
abstract final class AppColors {
  /// Progress bars and marks only: white on it is 2.94:1.
  static const brand = Color(0xFFF37021);
  static const primary = Color(0xFFB04709);
  static const primaryBg = Color(0xFFFFF1E8);
  static const text = Color(0xFF1F2328);
  static const textSecondary = Color(0xFF5B636E);
  static const line = Color(0xFFE6E8EB);
  static const page = Color(0xFFFAFAFA);
  static const success = Color(0xFF1E7A3C);
  static const successBg = Color(0xFFE8F5EC);
  static const warning = Color(0xFF9A5B00);
  static const warningBg = Color(0xFFFFF4DB);
  static const error = Color(0xFFB42318);
  static const errorBg = Color(0xFFFDECEA);
  static const info = Color(0xFF1D5FA8);
  static const infoBg = Color(0xFFE8F1FB);
  static const neutral = Color(0xFF4B5563);
  static const neutralBg = Color(0xFFF1F2F4);
}

/// A figure that leads a card: 26 px, digits of one width.
const figureStyle = TextStyle(
  fontSize: 26,
  height: 1.2,
  fontWeight: FontWeight.w700,
  fontFeatures: [FontFeature.tabularFigures()],
);

const captionStyle = TextStyle(fontSize: 13, height: 1.5, color: AppColors.textSecondary);

ThemeData appTheme() {
  final buttonShape = RoundedRectangleBorder(borderRadius: BorderRadius.circular(8));
  const buttonText = TextStyle(
    fontFamily: 'BeVietnamPro',
    fontFamilyFallback: ['BeVietnamProVN'],
    fontSize: 14,
    fontWeight: FontWeight.w600,
  );
  const buttonSize = Size(64, 48);
  TextStyle size(double size, double height, [FontWeight weight = FontWeight.w400]) =>
      TextStyle(fontSize: size, height: height, fontWeight: weight, letterSpacing: 0);
  return ThemeData(
    fontFamily: 'BeVietnamPro',
    fontFamilyFallback: const ['BeVietnamProVN'],
    colorScheme: ColorScheme.fromSeed(seedColor: AppColors.primary).copyWith(
      primary: AppColors.primary,
      onPrimary: Colors.white,
      secondaryContainer: AppColors.primaryBg,
      onSecondaryContainer: AppColors.primary,
      surface: Colors.white,
      onSurface: AppColors.text,
      onSurfaceVariant: AppColors.textSecondary,
      surfaceContainerHigh: Colors.white, // dialogs
      surfaceContainer: Colors.white, // menus, the bottom bar
      outline: AppColors.textSecondary,
      outlineVariant: AppColors.line,
      error: AppColors.error,
    ),
    scaffoldBackgroundColor: AppColors.page,
    textTheme: TextTheme(
      headlineMedium: size(26, 1.2, FontWeight.w700),
      headlineSmall: size(18, 1.4, FontWeight.w600), // dialog titles
      titleLarge: size(18, 1.4, FontWeight.w600),
      titleMedium: size(15, 1.4, FontWeight.w600),
      bodyLarge: size(16, 1.5),
      bodyMedium: size(14, 1.5),
      bodySmall: size(13, 1.5),
      labelLarge: size(14, 1.4, FontWeight.w600),
    ),
    appBarTheme: const AppBarTheme(
      backgroundColor: Colors.white,
      scrolledUnderElevation: 0,
      shape: Border(bottom: BorderSide(color: AppColors.line)),
      titleTextStyle: TextStyle(
        fontFamily: 'BeVietnamPro',
        fontFamilyFallback: ['BeVietnamProVN'],
        fontSize: 22,
        height: 1.3,
        fontWeight: FontWeight.w700,
        color: AppColors.text,
      ),
    ),
    cardTheme: CardThemeData(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      clipBehavior: Clip.antiAlias,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(10),
        side: const BorderSide(color: AppColors.line),
      ),
    ),
    dialogTheme: DialogThemeData(shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10))),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(minimumSize: buttonSize, shape: buttonShape, textStyle: buttonText),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(minimumSize: buttonSize, shape: buttonShape, textStyle: buttonText),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(minimumSize: buttonSize, shape: buttonShape, textStyle: buttonText),
    ),
    segmentedButtonTheme: SegmentedButtonThemeData(style: ButtonStyle(shape: WidgetStatePropertyAll(buttonShape))),
    inputDecorationTheme: InputDecorationThemeData(border: OutlineInputBorder(borderRadius: BorderRadius.circular(8))),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: Colors.white,
      indicatorColor: AppColors.primaryBg,
      iconTheme: WidgetStateProperty.resolveWith(
        (s) => IconThemeData(color: s.contains(WidgetState.selected) ? AppColors.primary : AppColors.textSecondary),
      ),
      labelTextStyle: WidgetStateProperty.resolveWith(
        (s) => s.contains(WidgetState.selected)
            ? const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: AppColors.primary)
            : const TextStyle(fontSize: 12, color: AppColors.textSecondary),
      ),
    ),
    progressIndicatorTheme: const ProgressIndicatorThemeData(
      color: AppColors.brand,
      linearTrackColor: AppColors.primaryBg,
    ),
    dividerTheme: const DividerThemeData(color: AppColors.line),
  );
}
