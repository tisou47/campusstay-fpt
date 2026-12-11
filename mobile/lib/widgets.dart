import 'package:material_ui/material_ui.dart';

enum NoticeKind {
  info(Icons.info_outline, Color(0xFFE6F4FF), Color(0xFF0958D9)),
  success(Icons.check_circle_outline, Color(0xFFF6FFED), Color(0xFF237804)),
  warning(Icons.warning_amber, Color(0xFFFFFBE6), Color(0xFF874D00)),
  error(Icons.error_outline, Color(0xFFFFF2F0), Color(0xFFA8071A));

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
                  ?action,
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
