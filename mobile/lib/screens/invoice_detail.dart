import 'dart:async';

import 'package:flutter/services.dart';
import 'package:gal/gal.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';
import 'payment_report.dart';

@visibleForTesting
http.Client qrClient = http.Client();

@visibleForTesting
Future<void> Function(Uint8List bytes, String name) saveImage = (bytes, name) => Gal.putImageBytes(bytes, name: name);

/// One invoice, asked again every 5 s while it is open and owed.
class InvoiceDetailScreen extends StatefulWidget {
  const InvoiceDetailScreen(this.store, this.id, {super.key});

  final StudentStore store;
  final int id;

  @override
  State<InvoiceDetailScreen> createState() => _InvoiceDetailScreenState();
}

class _InvoiceDetailScreenState extends State<InvoiceDetailScreen> {
  StudentStore get store => widget.store;

  @override
  void initState() {
    super.initState();
    store.watchInvoice(widget.id);
  }

  @override
  void dispose() {
    store.unwatchInvoice();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Hóa đơn')),
    body: ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final invoice = store.invoices?.where((i) => i.id == widget.id).firstOrNull;
        return StoreList(
          store,
          loaded: invoice != null,
          children: () => [
            Section(
              title: invoice!.code,
              trailing: StatusTag(invoiceStatusLabel(invoice.status, invoice.paidAmount), invoice.status),
              children: [InvoiceBody(store, invoice)],
            ),
            for (final room in invoice.utility) _UtilityCard(room),
            if (invoice.transactions.isNotEmpty)
              Section(title: 'Giao dịch', children: [for (final t in invoice.transactions) _TransactionRow(t)]),
          ],
        );
      },
    ),
  );
}

/// How a utility invoice was computed for one room: what went over the quota × price, split by nights.
class _UtilityCard extends StatelessWidget {
  const _UtilityCard(this.u);

  final Utility u;

  @override
  Widget build(BuildContext context) {
    String use(num used, String unit, num quota, num excess, num price) =>
        '${formatNumber(used)} $unit, định mức ${formatNumber(quota)}, '
        'vượt ${formatNumber(excess)} × ${formatVnd(price)}';
    return Section(
      title: 'Cách tính điện nước',
      children: [
        InfoRow('Phòng', u.room),
        InfoRow('Điện', use(u.elecUsed, 'kWh', u.elecQuota, u.elecExcess, u.elecPrice)),
        InfoRow('Nước', use(u.waterUsed, 'm³', u.waterQuota, u.waterExcess, u.waterPrice)),
        InfoRow('Cả phòng', formatVnd(u.roomTotal)),
        InfoRow('Số đêm của bạn', '${u.nights}/${u.roomNights}'),
        InfoRow('Phần của bạn', formatVnd(u.amount)),
      ],
    );
  }
}

class _TransactionRow extends StatelessWidget {
  const _TransactionRow(this.t);

  final Transaction t;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Wrap(
        spacing: 8,
        runSpacing: 4,
        children: [
          Text(formatVn(t.receivedAt)),
          Text(formatVnd(t.amount), style: const TextStyle(fontWeight: FontWeight.bold)),
          StatusTag(labelOf(transactionResult, t.result), t.result),
        ],
      ),
      if (t.refundDue > 0)
        Text('Cần hoàn ${formatVnd(t.refundDue)}${t.refundedAmount >= t.refundDue ? ' (đã hoàn)' : ''}'),
    ],
  );
}

/// One invoice: its lines, totals, and while money is owed how to transfer it.
class InvoiceBody extends StatelessWidget {
  const InvoiceBody(this.store, this.invoice, {super.key});

  final StudentStore store;
  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    final payment = invoice.payment;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        for (final line in invoice.lines) _Money(line.description, line.amount),
        const Divider(),
        _Money('Tổng cộng', invoice.amount, bold: true),
        _Money('Đã trả', invoice.paidAmount),
        _Money('Còn lại', invoice.remaining, bold: true),
        if (invoice.note != null) Text(invoice.note!),
        if (payment != null) _PaymentBox(invoice, payment, store.serverClock),
        ...paymentReportRows(context, store, invoice),
      ],
    );
  }
}

class _Money extends StatelessWidget {
  const _Money(this.label, this.amount, {this.bold = false});

  final String label;
  final num amount;
  final bool bold;

  @override
  Widget build(BuildContext context) {
    final style = bold ? const TextStyle(fontWeight: FontWeight.bold) : null;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      spacing: 8,
      children: [
        Expanded(child: Text(label, style: style)),
        Text(formatVnd(amount), style: style),
      ],
    );
  }
}

class _PaymentBox extends StatelessWidget {
  const _PaymentBox(this.invoice, this.payment, this.clock);

  final Invoice invoice;
  final Payment payment;

  /// Null until the server's time is known: then no countdown.
  final ServerClock? clock;

  @override
  Widget build(BuildContext context) {
    final dueAt = invoice.dueAt;
    final clock = this.clock;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        // The key: a new amount is a new QR.
        _QrCode(payment, name: invoice.code, key: ValueKey(payment.qrUrl)),
        InfoRow.widget(
          'Số tiền',
          // Banking apps take digits only.
          Copyable(formatVnd(payment.amount), name: 'số tiền', copied: payment.amount.toStringAsFixed(0)),
        ),
        InfoRow.widget('Số tài khoản', Copyable(payment.accountNo, name: 'số tài khoản')),
        InfoRow('Tên tài khoản', payment.accountName),
        InfoRow.widget('Nội dung chuyển khoản', Copyable(payment.content, name: 'nội dung')),
        if (dueAt != null && clock == null) InfoRow('Hạn thanh toán', formatVn(dueAt)),
        if (dueAt != null && clock != null)
          InfoRow.widget(
            'Hạn thanh toán',
            Countdown(
              clock,
              builder: (now) {
                final left = dueAt.difference(now);
                return Text(
                  '${left > Duration.zero ? 'còn ${formatCountdown(left)}' : 'Đã quá hạn'} (${formatVn(dueAt)})',
                );
              },
            ),
          ),
        Text(
          'Ghi đúng nội dung ${payment.content} để hệ thống tự ghi nhận. '
          'Trả thiếu thì chuyển thêm phần còn lại với cùng nội dung.',
        ),
      ],
    );
  }
}

/// The QR image, downloaded once: the bytes on screen are the ones saved. Without it the transfer details are enough.
class _QrCode extends StatefulWidget {
  const _QrCode(this.payment, {super.key, required this.name});

  final Payment payment;
  final String name;

  @override
  State<_QrCode> createState() => _QrCodeState();
}

class _QrCodeState extends State<_QrCode> {
  late Future<Uint8List?> _image = _download();
  bool _saving = false;

  /// Null when VietQR does not answer with an image.
  Future<Uint8List?> _download() async {
    try {
      final r = await qrClient.get(Uri.parse(widget.payment.qrUrl)).timeout(const Duration(seconds: 15));
      final isImage = r.headers['content-type']?.startsWith('image/') ?? false;
      return r.statusCode == 200 && isImage ? r.bodyBytes : null;
    } on Exception {
      return null;
    }
  }

  Future<void> _save(Uint8List image) async {
    final messenger = ScaffoldMessenger.of(context);
    setState(() => _saving = true);
    var result = 'Đã lưu mã QR vào thư viện ảnh';
    try {
      await saveImage(image, 'campusstay-${widget.name}');
    } on GalException catch (e) {
      result = e.type == GalExceptionType.permissionDenied
          ? 'Chưa lưu được: hãy cho phép CampusStay lưu ảnh trong Cài đặt của máy'
          : 'Không lưu được mã QR vào máy';
    } on PlatformException {
      result = 'Không lưu được mã QR vào máy';
    }
    showMessage(messenger, result);
    if (mounted) setState(() => _saving = false);
  }

  @override
  Widget build(BuildContext context) => FutureBuilder(
    future: _image,
    builder: (context, snapshot) {
      if (snapshot.connectionState != ConnectionState.done) {
        return const SkeletonBox(height: 260);
      }
      final image = snapshot.data;
      if (image == null) {
        return Notice(
          NoticeKind.warning,
          'Không tải được mã QR. Hãy chuyển khoản theo thông tin bên dưới.',
          action: TextButton(onPressed: () => setState(() => _image = _download()), child: const Text('Tải lại mã QR')),
        );
      }
      return Column(
        children: [
          Image.memory(
            image,
            height: 260,
            semanticLabel: 'Mã QR chuyển khoản ${formatVnd(widget.payment.amount)} cho hóa đơn ${widget.name}',
          ),
          OutlinedButton.icon(
            onPressed: _saving ? null : () => _save(image),
            icon: const Icon(Icons.download),
            label: const Text('Lưu mã QR vào máy'),
          ),
        ],
      );
    },
  );
}
