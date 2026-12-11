import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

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
        if (payment != null) _PaymentBox(payment, dueAt: invoice.dueAt, clock: store.serverClock!),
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
  const _PaymentBox(this.payment, {required this.dueAt, required this.clock});

  final Payment payment;
  final DateTime? dueAt;
  final ServerClock clock;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    spacing: 8,
    children: [
      InfoRow('Số tiền', formatVnd(payment.amount)),
      InfoRow('Số tài khoản', payment.accountNo),
      InfoRow('Tên tài khoản', payment.accountName),
      InfoRow('Nội dung chuyển khoản', payment.content),
    ],
  );
}
