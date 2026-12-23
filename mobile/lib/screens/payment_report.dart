import 'package:material_ui/material_ui.dart';

import '../format.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// What an invoice shows about "Tôi đã chuyển khoản". Empty from an older server, and once the money was received
/// (the transactions show it).
List<Widget> paymentReportRows(BuildContext context, StudentStore store, Invoice invoice) {
  final report = invoice.report;
  final owed = invoice.remaining > 0;
  return [
    if (report?.status == 'WAITING') ...[
      Notice(
        NoticeKind.info,
        'Đang chờ quản lý KTX kiểm tra',
        description: 'Bạn báo đã chuyển ${formatVnd(report!.amount)} ngày ${formatDate(report.transferredOn)}.',
      ),
      if (invoice.applicationId != null && invoice.payment != null && invoice.dueAt != null)
        Text('Suất phòng được giữ tới ${formatVn(invoice.dueAt!)}'),
    ],
    if (report?.status == 'REJECTED' && owed) ...[
      Notice(NoticeKind.warning, 'Quản lý KTX chưa thấy khoản bạn báo', description: 'Lý do: ${report!.rejectReason}'),
      if (!invoice.canReport) const Text('Hãy mang biên lai tới văn phòng KTX.'),
    ],
    if (invoice.canReport)
      OutlinedButton(
        onPressed: () =>
            Navigator.push(context, MaterialPageRoute<void>(builder: (_) => PaymentReportScreen(store, invoice))),
        child: const Text('Tôi đã chuyển khoản'),
      ),
  ];
}

/// The student says they transferred money for an invoice: how much, on which day, and the bank's reference.
class PaymentReportScreen extends StatefulWidget {
  const PaymentReportScreen(this.store, this.invoice, {super.key});

  final StudentStore store;
  final Invoice invoice;

  @override
  State<PaymentReportScreen> createState() => _PaymentReportScreenState();
}

class _PaymentReportScreenState extends State<PaymentReportScreen> {
  late final _amount = TextEditingController(text: '${widget.invoice.remaining}');
  final _reference = TextEditingController();
  late DateTime _day = _today;

  /// The business day in Việt Nam, by the server's clock: no day after it may be picked.
  DateTime get _today {
    final vn = (widget.store.serverClock?.now ?? DateTime.now()).toUtc().add(const Duration(hours: 7));
    return DateTime(vn.year, vn.month, vn.day);
  }

  /// Dots and spaces are only grouping: "1.200.000" is 1200000.
  int? get _value {
    final v = int.tryParse(_amount.text.replaceAll(RegExp(r'[.\s]'), ''));
    return v != null && v >= 1 ? v : null;
  }

  static String _iso(DateTime d) => d.toIso8601String().substring(0, 10);

  @override
  void dispose() {
    _amount.dispose();
    _reference.dispose();
    super.dispose();
  }

  Future<void> _pick() async {
    final today = _today;
    final day = await showDatePicker(
      context: context,
      firstDate: today.subtract(const Duration(days: 365)),
      lastDate: today,
      initialDate: _day.isAfter(today) ? today : _day,
    );
    if (day != null) setState(() => _day = day);
  }

  Future<void> _send() async {
    final reference = _reference.text.trim();
    final sent = await runWrite(
      context,
      () => widget.store.reportPayment(widget.invoice.id, {
        'amount': _value!,
        'transferredOn': _iso(_day),
        'reference': reference.isEmpty ? null : reference,
      }),
      'Đã gửi báo cáo cho quản lý KTX',
    );
    if (sent && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Báo đã chuyển khoản')),
    body: ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) => StoreList(
        widget.store,
        loaded: true,
        children: () => [
          Text('Hóa đơn ${widget.invoice.code}, còn phải trả ${formatVnd(widget.invoice.remaining)}'),
          const Text('Báo cáo này không thay cho việc chuyển tiền. Quản lý KTX sẽ kiểm tra với ngân hàng.'),
          TextField(
            key: const ValueKey('amount'),
            controller: _amount,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: 'Số tiền đã chuyển (đồng)'),
            onChanged: (_) => setState(() {}),
          ),
          Text('Ngày chuyển: ${formatDate(_iso(_day))}'),
          OutlinedButton(onPressed: _pick, child: const Text('Chọn ngày chuyển')),
          TextField(
            key: const ValueKey('reference'),
            controller: _reference,
            maxLength: 60,
            decoration: const InputDecoration(
              labelText: 'Mã giao dịch ngân hàng (không bắt buộc)',
              helperText: 'Có trong tin nhắn hoặc biên lai của ngân hàng',
              helperMaxLines: 2,
            ),
          ),
          FilledButton(onPressed: widget.store.busy || _value == null ? null : _send, child: const Text('Gửi báo cáo')),
        ],
      ),
    ),
  );
}
