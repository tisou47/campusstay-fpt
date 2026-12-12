import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import 'format.dart';
import 'next_step.dart';
import 'screens/home.dart';
import 'screens/invoices.dart';
import 'screens/login.dart';
import 'screens/notifications.dart';
import 'screens/profile.dart';
import 'screens/registration.dart';
import 'screens/room.dart';
import 'session.dart';
import 'student_store.dart';
import 'widgets.dart';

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
        home: session.token == null ? LoginScreen(session: session) : HomeShell(session: session),
      ),
    );
  }
}

class HomeShell extends StatefulWidget {
  const HomeShell({super.key, required this.session});

  final Session session;

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  late final _store = StudentStore(widget.session.api, widget.session.drafts);
  var _tab = AppTab.home;

  void _open(AppTab tab) => setState(() => _tab = tab);

  @override
  void dispose() {
    _store.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: _store,
    builder: (context, _) {
      final unread = _store.notifications?.where((n) => !n.read).length ?? 0;
      return Scaffold(
        appBar: AppBar(
          title: const Text('CampusStay'),
          actions: [
            IconButton(
              tooltip: 'Thông báo',
              icon: Badge.count(
                count: unread,
                isLabelVisible: unread > 0,
                child: const Icon(Icons.notifications_outlined),
              ),
              onPressed: () =>
                  Navigator.push(context, MaterialPageRoute<void>(builder: (_) => NotificationsScreen(_store))),
            ),
            PopupMenuButton<VoidCallback>(
              tooltip: 'Tài khoản',
              icon: const Icon(Icons.account_circle_outlined),
              onSelected: (action) => action(),
              itemBuilder: (context) => [
                PopupMenuItem(
                  value: () => Navigator.push(context, MaterialPageRoute<void>(builder: (_) => ProfileScreen(_store))),
                  child: const Text('Hồ sơ'),
                ),
                PopupMenuItem(value: widget.session.logout, child: const Text('Đăng xuất')),
              ],
            ),
          ],
        ),
        body: Column(
          children: [
            if (_store.clock?.demo ?? false) _DemoClock(_store.serverClock!),
            if (_store.busy) const LinearProgressIndicator(),
            Expanded(
              child: switch (_tab) {
                AppTab.home => HomeScreen(_store, onOpen: _open),
                AppTab.registration => RegistrationScreen(_store),
                AppTab.room => RoomScreen(_store),
                AppTab.invoices => InvoicesScreen(_store),
              },
            ),
          ],
        ),
        bottomNavigationBar: NavigationBar(
          selectedIndex: _tab.index,
          onDestinationSelected: (i) => _open(AppTab.values[i]),
          destinations: const [
            NavigationDestination(icon: Icon(Icons.home_outlined), label: 'Trang chủ'),
            NavigationDestination(icon: Icon(Icons.assignment_outlined), label: 'Đăng ký'),
            NavigationDestination(icon: Icon(Icons.bed_outlined), label: 'Phòng'),
            NavigationDestination(icon: Icon(Icons.receipt_long_outlined), label: 'Hóa đơn'),
          ],
        ),
      );
    },
  );
}

class _DemoClock extends StatelessWidget {
  const _DemoClock(this.clock);

  final ServerClock clock;

  @override
  Widget build(BuildContext context) => Container(
    width: double.infinity,
    color: const Color(0xFFFFE7BA),
    padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
    child: Countdown(clock, builder: (now) => Text('Giờ demo: ${formatVn(now)}')),
  );
}
