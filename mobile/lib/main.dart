import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'screens/login.dart';
import 'session.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final session = Session(
    storage: const FlutterSecureStorage(),
    client: http.Client(),
    base: const String.fromEnvironment('API_BASE', defaultValue: 'https://campusstay.bid'),
  );
  await session.load();
  runApp(CampusStayApp(session: session));
}

const _orange = Color(0xFFF37021);

class CampusStayApp extends StatelessWidget {
  const CampusStayApp({super.key, required this.session});

  final Session session;

  @override
  Widget build(BuildContext context) {
    final colors = ColorScheme.fromSeed(seedColor: _orange);
    return ListenableBuilder(
      listenable: session,
      builder: (context, _) => MaterialApp(
        // A new login or a logout starts a new navigator: no screen or dialog of the old one stays open.
        key: ValueKey(session.token),
        title: 'CampusStay',
        restorationScopeId: 'app',
        locale: const Locale('vi'),
        supportedLocales: const [Locale('vi')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        theme: ThemeData(
          colorScheme: colors.copyWith(primary: _orange),
          // Orange text on white is too faint to read; text buttons use the darker tone.
          textButtonTheme: TextButtonThemeData(style: TextButton.styleFrom(foregroundColor: colors.primary)),
          outlinedButtonTheme: OutlinedButtonThemeData(
            style: OutlinedButton.styleFrom(foregroundColor: colors.primary),
          ),
        ),
        home: session.token == null ? LoginScreen(session: session) : const HomeShell(),
      ),
    );
  }
}

class HomeShell extends StatelessWidget {
  const HomeShell({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
    bottomNavigationBar: NavigationBar(
      destinations: const [
        NavigationDestination(icon: Icon(Icons.home_outlined), label: 'Trang chủ'),
        NavigationDestination(icon: Icon(Icons.assignment_outlined), label: 'Đăng ký'),
      ],
    ),
  );
}
