import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// The bảng tin, then the student's own notifications, both in the server's order. Opening a post, or tapping a
/// notification, marks it read.
class NotificationsScreen extends StatefulWidget {
  const NotificationsScreen(this.store, {super.key});

  final StudentStore store;

  @override
  State<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends State<NotificationsScreen> {
  final _open = <int>{};

  Future<void> _read(Future<void> Function() read) => runWrite(context, () async {
    await read();
    return true;
  }, null);

  void _toggle(Announcement a) {
    final opened = _open.add(a.id);
    setState(() {
      if (!opened) _open.remove(a.id);
    });
    if (opened && !a.read) _read(() => widget.store.readAnnouncement(a.id));
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Thông báo')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        final StudentStore(:announcements, :notifications) = widget.store;
        return StoreList(
          widget.store,
          loaded: announcements != null || notifications != null,
          children: () => [
            if (announcements != null) ...[
              const _Heading('Bảng tin'),
              if (announcements.isEmpty) const Notice(NoticeKind.info, 'Chưa có tin nào'),
              for (final a in announcements) _post(context, a),
            ],
            if (notifications != null) ...[
              const _Heading('Thông báo của bạn'),
              if (notifications.isEmpty) const Notice(NoticeKind.info, 'Chưa có thông báo nào'),
              for (final n in notifications) _notification(context, n),
            ],
          ],
        );
      },
    ),
  );

  Widget _post(BuildContext context, Announcement a) {
    final open = _open.contains(a.id);
    return MergeSemantics(
      key: ValueKey('post-${a.id}'),
      child: Semantics(
        button: true,
        expanded: open,
        child: InkWell(
          onTap: () => _toggle(a),
          child: Section(
            title: a.title,
            trailing: Wrap(
              spacing: 8,
              runSpacing: 4,
              children: [
                if (a.pinned) const StatusTag('Ghim', 'INFO'),
                if (!a.read) const StatusTag('Chưa đọc', 'UNPAID'),
              ],
            ),
            children: [
              if (open) Text(a.body),
              Text(
                '${labelOf(announcementCategory, a.category)} · ${formatVn(a.createdAt)}',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _notification(BuildContext context, AppNotification n) => MergeSemantics(
    key: ValueKey(n.id),
    child: InkWell(
      onTap: n.read ? null : () => _read(() => widget.store.markRead(n.id)),
      child: Section(
        title: n.title,
        trailing: n.read ? null : const StatusTag('Chưa đọc', 'UNPAID'),
        children: [
          Text(n.body),
          Text(formatVn(n.createdAt), style: Theme.of(context).textTheme.bodySmall),
        ],
      ),
    ),
  );
}

class _Heading extends StatelessWidget {
  const _Heading(this.text);

  final String text;

  @override
  Widget build(BuildContext context) =>
      Semantics(header: true, child: Text(text, style: Theme.of(context).textTheme.titleLarge));
}
