import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'api_client.dart';
import 'format.dart';
import 'student_store.dart';
import 'theme.dart';

enum NoticeKind {
  info(Icons.info_outline, AppColors.infoBg, AppColors.info),
  success(Icons.check_circle_outline, AppColors.successBg, AppColors.success),
  warning(Icons.warning_amber, AppColors.warningBg, AppColors.warning),
  error(Icons.error_outline, AppColors.errorBg, AppColors.error),
  neutral(Icons.info_outline, AppColors.neutralBg, AppColors.neutral);

  const NoticeKind(this.icon, this.background, this.foreground);

  final IconData icon;
  final Color background;
  final Color foreground;
}

/// A coloured message box, like the web's Alert; [action] sits under the text.
class Notice extends StatelessWidget {
  const Notice(this.kind, this.title, {super.key, this.description, this.action});

  final NoticeKind kind;
  final String title;
  final String? description;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      liveRegion: kind == NoticeKind.error,
      child: Container(
        width: double.infinity,
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: kind.background, borderRadius: BorderRadius.circular(8)),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(kind.icon, color: kind.foreground),
            const SizedBox(width: 8),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: TextStyle(color: kind.foreground, fontWeight: FontWeight.w600),
                  ),
                  if (description != null) Text(description!),
                  if (action != null)
                    // Its text starts where the words above start.
                    TextButtonTheme(
                      data: TextButtonThemeData(
                        style: Theme.of(context).textButtonTheme.style?.copyWith(
                          padding: const WidgetStatePropertyAll(EdgeInsets.zero),
                          alignment: Alignment.centerLeft,
                        ),
                      ),
                      child: action!,
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Says in place of [what] that it could not be loaded, with a retry.
class LoadError extends StatelessWidget {
  const LoadError(this.store, this.what, {super.key});

  final StudentStore store;

  /// "điểm uy tín"
  final String what;

  @override
  Widget build(BuildContext context) => Notice(
    NoticeKind.error,
    'Không tải được $what.',
    action: TextButton(onPressed: store.refreshAll, child: const Text('Thử lại')),
  );
}

/// The scrolling body of a screen: pull to refresh, what could not be loaded with a retry, then the content.
class StoreList extends StatelessWidget {
  const StoreList(this.store, {super.key, required this.loaded, required this.children});

  final StudentStore store;
  final bool loaded;

  /// Called only once [loaded].
  final List<Widget> Function() children;

  @override
  Widget build(BuildContext context) {
    final error = store.error;
    return RefreshIndicator(
      onRefresh: store.refreshAll,
      child: LayoutBuilder(
        builder: (context, box) => SingleChildScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16),
          child: ConstrainedBox(
            constraints: BoxConstraints(minHeight: box.maxHeight - 32),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (error != null)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 12),
                    child: Notice(
                      NoticeKind.error,
                      'Không tải được ${store.failedParts}.',
                      description: error.message,
                      action: TextButton(onPressed: store.refreshAll, child: const Text('Thử lại')),
                    ),
                  ),
                if (loaded)
                  // Its own column, so the error box coming and going does not reset what the user typed below.
                  Column(
                    key: const ValueKey('content'),
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    spacing: 12,
                    children: children(),
                  )
                else if (error == null)
                  const Skeleton(),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// The title of a screen opened over the tabs: shrinks to fit, so large text never cuts off the room number.
class ScreenTitle extends StatelessWidget {
  const ScreenTitle(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => FittedBox(fit: BoxFit.scaleDown, child: Text(text));
}

/// Grey cards in the place of the ones being loaded.
class Skeleton extends StatelessWidget {
  const Skeleton({super.key});

  @override
  Widget build(BuildContext context) => Semantics(
    label: 'Đang tải',
    child: Column(
      spacing: 12,
      children: [
        for (final lines in const [1, 3, 2])
          Section(
            children: [
              for (final width in [0.5, for (var i = 0; i < lines; i++) i.isEven ? 1.0 : 0.75])
                FractionallySizedBox(
                  alignment: Alignment.centerLeft,
                  widthFactor: width,
                  child: const SkeletonBox(height: 16),
                ),
            ],
          ),
      ],
    ),
  );
}

class SkeletonBox extends StatelessWidget {
  const SkeletonBox({super.key, this.height});

  final double? height;

  @override
  Widget build(BuildContext context) => Container(
    height: height,
    decoration: BoxDecoration(color: AppColors.neutralBg, borderRadius: BorderRadius.circular(4)),
  );
}

/// A card with a title; [trailing] goes under the title when there is no room beside it.
class Section extends StatelessWidget {
  const Section({super.key, this.title, this.trailing, required this.children});

  final String? title;
  final Widget? trailing;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 8,
        children: [
          if (title != null)
            Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 8,
              runSpacing: 4,
              children: [
                Text(title!, style: Theme.of(context).textTheme.titleMedium),
                ?trailing,
              ],
            ),
          ...children,
        ],
      ),
    ),
  );
}

class InfoRow extends StatelessWidget {
  InfoRow(this.label, String value, {super.key}) : value = Text(value);

  const InfoRow.widget(this.label, this.value, {super.key});

  final String label;
  final Widget value;

  @override
  Widget build(BuildContext context) => Row(
    crossAxisAlignment: CrossAxisAlignment.center,
    children: [
      Expanded(
        flex: 2,
        child: Text(label, style: TextStyle(color: Theme.of(context).colorScheme.onSurfaceVariant)),
      ),
      const SizedBox(width: 8),
      Expanded(flex: 3, child: value),
    ],
  );
}

/// The same tones as the web; a code left out here is neutral.
const _tones = {
  'INFO': NoticeKind.info,
  'PENDING_PAYMENT': NoticeKind.warning,
  // đơn đổi phòng
  'INVITED': NoticeKind.info,
  'PENDING': NoticeKind.warning,
  'APPROVED': NoticeKind.success,
  'REJECTED': NoticeKind.error,
  'PAID_WAITING_ALLOCATION': NoticeKind.info,
  'ALLOCATED': NoticeKind.success,
  'LATE_PAYMENT_HOLD': NoticeKind.info,
  'UNPAID': NoticeKind.warning,
  'PARTIALLY_PAID': NoticeKind.warning,
  'PAID': NoticeKind.success,
  'MATCHED': NoticeKind.success,
  'UNDERPAID': NoticeKind.warning,
  'OVERPAID': NoticeKind.info,
  'LATE': NoticeKind.info,
  'UNMATCHED': NoticeKind.error,
  'ASSIGNED': NoticeKind.info,
  'CHECKED_IN': NoticeKind.success,
  'OVERSTAY': NoticeKind.error,
  'CHECKOUT_PENDING': NoticeKind.warning,
  'CHECKOUT_REVIEW': NoticeKind.warning,
  'TRANSFERRED': NoticeKind.info,
  'NO_SHOW': NoticeKind.warning,
  // người thân ngày gia đình
  'INSIDE': NoticeKind.info,
  'OVERDUE': NoticeKind.error,
  'LEFT': NoticeKind.success,
  'ACTIVE': NoticeKind.success,
  'RESERVED': NoticeKind.warning,
  'DROPPED': NoticeKind.error,
};

/// Loads [load] once and again on [reload]; shows its error with a retry.
abstract class Loading<W extends StatefulWidget, T> extends State<W> {
  T? data;
  ApiException? error;
  int _request = 0;

  Future<T> load();

  /// The notice title when [load] fails.
  String get loadError;

  @override
  void initState() {
    super.initState();
    reload();
  }

  Future<void> reload() async {
    final mine = ++_request;
    try {
      final value = await load();
      if (!mounted || mine != _request) return;
      setState(() {
        data = value;
        error = null;
      });
    } on ApiException catch (e) {
      if (mounted && mine == _request) setState(() => error = e);
    }
  }

  List<Widget> get errorNotice => [
    if (error != null)
      Notice(
        NoticeKind.error,
        loadError,
        description: error!.message,
        action: TextButton(onPressed: reload, child: const Text('Thử lại')),
      ),
  ];
}

/// [text] coloured by what the status [code] means.
class StatusTag extends StatelessWidget {
  const StatusTag(this.text, this.code, {super.key});

  final String text;
  final String code;

  @override
  Widget build(BuildContext context) {
    final tone = _tones[code] ?? NoticeKind.neutral;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
      decoration: BoxDecoration(color: tone.background, borderRadius: BorderRadius.circular(4)),
      child: Text(
        text,
        style: TextStyle(color: tone.foreground, fontWeight: FontWeight.w500),
      ),
    );
  }
}

/// Rebuilds every second while [clock] runs; [onExpire] runs once when [target] passes on screen (not if already past).
class Countdown extends StatefulWidget {
  const Countdown(this.clock, {super.key, this.target, this.onExpire, required this.builder});

  final ServerClock clock;
  final DateTime? target;
  final VoidCallback? onExpire;
  final Widget Function(DateTime now) builder;

  @override
  State<Countdown> createState() => _CountdownState();
}

class _CountdownState extends State<Countdown> {
  late final Timer _timer = Timer.periodic(const Duration(seconds: 1), (_) => _tick());
  bool _running = false;

  bool get _left => widget.target != null && widget.target!.isAfter(widget.clock.now);

  @override
  void initState() {
    super.initState();
    _running = _left;
    _timer;
  }

  void _tick() {
    final expired = _running && !_left;
    _running = _left;
    setState(() {});
    if (expired) widget.onExpire?.call();
  }

  @override
  void dispose() {
    _timer.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.builder(widget.clock.now);
}

/// Runs a write of the store and says how it went. True when it was done.
Future<bool> runWrite(BuildContext context, Future<bool> Function() write, String? success) async {
  final messenger = ScaffoldMessenger.of(context);
  try {
    final done = await write();
    if (done && success != null) showMessage(messenger, success);
    return done;
  } on ApiException catch (e) {
    if (e.status != 401) showMessage(messenger, e.message);
    return false;
  }
}

/// Asks before something that cannot be undone. [action] names it on the button.
Future<bool> confirm(BuildContext context, String question, String action) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(question),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Không')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: Text(action)),
        ],
      ),
    ) ??
    false;

/// [text] with a button that copies [copied] (or the text itself).
class Copyable extends StatelessWidget {
  const Copyable(this.text, {super.key, required this.name, this.copied});

  final String text;
  final String name;
  final String? copied;

  @override
  Widget build(BuildContext context) => Row(
    mainAxisSize: MainAxisSize.min,
    children: [
      Flexible(
        child: Text(text, style: const TextStyle(fontWeight: FontWeight.bold)),
      ),
      IconButton(
        tooltip: 'Sao chép $name',
        icon: const Icon(Icons.copy, size: 20),
        onPressed: () async {
          await Clipboard.setData(ClipboardData(text: copied ?? text));
          if (context.mounted) showMessage(ScaffoldMessenger.of(context), 'Đã sao chép $name');
        },
      ),
    ],
  );
}

/// Replaces the message on screen, so two quick actions do not queue up.
void showMessage(ScaffoldMessengerState messenger, String text) {
  if (!messenger.mounted) return; // logged out meanwhile
  messenger
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(text)));
}
