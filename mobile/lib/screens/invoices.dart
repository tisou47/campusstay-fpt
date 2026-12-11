import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../labels.dart';
import '../student_store.dart';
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
          Card(
            margin: EdgeInsets.zero,
            child: ListTile(
              title: Text(i.code),
              subtitle: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 4,
                children: [
                  Text('Kỳ ${i.termName} · ${formatVnd(i.amount)}'),
                  StatusTag(invoiceStatusLabel(i.status, i.paidAmount), i.status),
                ],
              ),
              trailing: const Icon(Icons.chevron_right),
              onTap: () =>
                  Navigator.push(context, MaterialPageRoute<void>(builder: (_) => InvoiceDetailScreen(store, i.id))),
            ),
          ),
      ],
    );
  }
}
