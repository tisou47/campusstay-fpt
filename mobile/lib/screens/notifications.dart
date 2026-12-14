import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// Newest first, as the server sends them; a tap marks one read.
class NotificationsScreen extends StatelessWidget {
  const NotificationsScreen(this.store, {super.key});

  final StudentStore store;

  Future<void> _read(BuildContext context, AppNotification n) => runWrite(context, () async {
    await store.markRead(n.id);
    return true;
  }, null);

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Thông báo')),
    body: ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final notifications = store.notifications;
        return StoreList(
          store,
          loaded: notifications != null,
          children: () => [
            if (notifications!.isEmpty) const Notice(NoticeKind.info, 'Chưa có thông báo nào'),
            for (final n in notifications)
              MergeSemantics(
                key: ValueKey(n.id),
                child: InkWell(
                  onTap: n.read ? null : () => _read(context, n),
                  child: Section(
                    title: n.title,
                    trailing: n.read ? null : const StatusTag('Chưa đọc', 'UNPAID'),
                    children: [
                      Text(n.body),
                      Text(formatVn(n.createdAt), style: Theme.of(context).textTheme.bodySmall),
                    ],
                  ),
                ),
              ),
          ],
        );
      },
    ),
  );
}
