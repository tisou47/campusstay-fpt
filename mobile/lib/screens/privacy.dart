import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../student_store.dart';
import '../widgets.dart';

/// The notice, word for word the same as the web's (kế hoạch quyền riêng tư, "Chữ của thông báo").
const _notice = [
  (
    'KTX giữ gì:',
    'họ tên, MSSV, email trường, giới tính, khóa, ngành; câu trả lời khảo sát; đơn đăng ký, lượt ở, hóa đơn, khoản '
        'hoàn; số tài khoản nhận hoàn; lý do bạn viết trong các đơn; ảnh phòng khi nhận, trả, kiểm tra và sửa chữa; họ '
        'tên, quan hệ và năm sinh của người thân bạn đăng ký ngày gia đình (tự xóa, mặc định sau 90 ngày).',
  ),
  ('Để làm gì:', 'xếp phòng, thu và hoàn tiền, sửa chữa, giải quyết khiếu nại.'),
  ('Ai xem được:', 'cán bộ KTX theo vai trò. Chỉ quản lý KTX thấy đủ số tài khoản của bạn.'),
  (
    'Giữ bao lâu:',
    'số tài khoản nhận hoàn tự xóa sau khi không còn khoản nào cần hoàn một thời gian (mặc định 90 ngày). Phần còn lại '
        'giữ tới khi bạn xin xóa.',
  ),
  (
    'Phần không xóa được:',
    'hóa đơn và chứng từ tiền, lượt ở, các đơn đã gửi, ảnh làm bằng chứng, nhật ký hệ thống. Bản sao lưu cũ tự hết hạn '
        'sau 30 ngày.',
  ),
  ('Quyền của bạn:', 'xem và tải dữ liệu của mình trên web, gửi yêu cầu xóa dữ liệu.'),
];

const _confirm =
    'Nếu được duyệt, họ tên, email, khảo sát và số tài khoản của bạn bị xóa. Bạn không đăng nhập được nữa và không '
    'khôi phục được. Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV.';

/// Hồ sơ, "Dữ liệu của tôi": the notice, where to download, and a request to erase. Nothing from an older server.
List<Widget> privacySections(BuildContext context, StudentStore store) {
  final p = store.privacy;
  if (p == null) return const [];
  final erasure = p.erasure;
  return [
    Section(
      title: 'Thông báo về dữ liệu cá nhân',
      children: [
        for (final (head, body) in _notice)
          Text.rich(
            TextSpan(
              children: [
                TextSpan(
                  text: head,
                  style: const TextStyle(fontWeight: FontWeight.bold),
                ),
                TextSpan(text: ' $body'),
              ],
            ),
          ),
        if (p.read)
          Text('Bạn đã đọc thông báo này lúc ${formatVn(p.readAt!)}.')
        else
          FilledButton(
            onPressed: store.busy
                ? null
                : () => runWrite(context, () => store.readNotice(p.noticeVersion), 'Đã ghi nhận'),
            child: const Text('Tôi đã đọc'),
          ),
      ],
    ),
    Section(
      title: 'Dữ liệu của tôi',
      children: [
        const Text('Tải dữ liệu của bạn trên web.'),
        if (erasure?.status == 'PENDING')
          const Notice(NoticeKind.info, 'Đang chờ quản lý KTX duyệt yêu cầu xóa dữ liệu')
        else ...[
          if (erasure?.status == 'REJECTED')
            Notice(NoticeKind.warning, 'Yêu cầu xóa dữ liệu bị từ chối', description: 'Lý do: ${erasure!.note}'),
          if (p.blockers.isNotEmpty) ...[
            const Text('Chưa gửi yêu cầu xóa được vì:'),
            for (final b in p.blockers) Text('• $b'),
          ],
          OutlinedButton(
            onPressed: p.blockers.isNotEmpty || store.busy ? null : () => _ask(context, store),
            child: const Text('Yêu cầu xóa dữ liệu'),
          ),
        ],
      ],
    ),
  ];
}

Future<void> _ask(BuildContext context, StudentStore store) async {
  final reason = TextEditingController();
  final send = await showDialog<bool>(
    context: context,
    builder: (context) => AlertDialog(
      title: const Text('Yêu cầu xóa dữ liệu?'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          spacing: 8,
          children: [
            const Text(_confirm),
            TextField(
              key: const ValueKey('erasure-reason'),
              controller: reason,
              maxLength: 500,
              minLines: 2,
              maxLines: 5,
              decoration: const InputDecoration(labelText: 'Lý do (không bắt buộc)'),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Thôi')),
        FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Gửi yêu cầu')),
      ],
    ),
  );
  final text = reason.text.trim();
  // Not disposed here: the closing dialog still animates with it; nothing else holds it.
  if ((send ?? false) && context.mounted) {
    await runWrite(
      context,
      () => store.requestErasure(text.isEmpty ? null : text),
      'Đã gửi yêu cầu. Quản lý KTX sẽ quyết định.',
    );
  }
}
