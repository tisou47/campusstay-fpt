import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../models.dart';
import '../student_store.dart';
import '../theme.dart';
import '../widgets.dart';
import 'invoice_detail.dart';

/// Every invoice across terms, newest first (the server's order).
class InvoicesScreen extends StatelessWidget {
  const InvoicesScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) {
    final invoices = store.invoices;
    return StoreList(
      store,
      loaded: invoices != null,
      children: () => [
        if (invoices!.isEmpty) const Notice(NoticeKind.info, 'Bạn chưa có hóa đơn nào.'),
        for (final i in invoices)
          _InvoiceCard(
            i,
            now: store.serverClock?.now,
            onTap: () =>
                Navigator.push(context, MaterialPageRoute<void>(builder: (_) => InvoiceDetailScreen(store, i.id))),
          ),
      ],
    );
  }
}

/// What is owed and by when lead, as on the web.
class _InvoiceCard extends StatelessWidget {
  const _InvoiceCard(this.invoice, {required this.now, required this.onTap});

  final Invoice invoice;

  /// Null until the server's time is known: then nothing is called overdue.
  final DateTime? now;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final Invoice(:status, :dueAt) = invoice;
    final owing = status == 'UNPAID' || status == 'PARTIALLY_PAID';
    final overdue = owing && dueAt != null && now != null && dueAt.isBefore(now!);
    return Card(
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            spacing: 8,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(owing ? 'Còn phải trả' : 'Số tiền', style: captionStyle),
                    Text(formatVnd(owing ? invoice.remaining : invoice.amount), style: figureStyle),
                    if (owing && dueAt != null)
                      Text(
                        '${overdue ? 'Quá hạn' : 'Hạn'} ${formatVn(dueAt)}',
                        style: TextStyle(fontWeight: FontWeight.w600, color: overdue ? AppColors.error : null),
                      ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 4,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Text(invoice.code, style: const TextStyle(fontSize: 13)),
                        Text('Kỳ ${invoice.termName}', style: captionStyle),
                        StatusTag(invoiceStatusLabel(status, invoice.paidAmount), status),
                      ],
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right, color: AppColors.textSecondary),
            ],
          ),
        ),
      ),
    );
  }
}
