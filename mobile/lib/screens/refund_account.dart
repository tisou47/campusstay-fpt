import 'package:material_ui/material_ui.dart';

import '../banks.dart';
import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

void openRefundAccount(BuildContext context, StudentStore store) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => RefundAccountScreen(store)));

/// Asks for the account, where money is waited for without one.
class MissingAccountNotice extends StatelessWidget {
  const MissingAccountNotice(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) => Notice(
    NoticeKind.warning,
    'Chưa có số tài khoản nhận tiền hoàn',
    description: 'Kế toán cần số này để chuyển tiền cho bạn.',
    action: FilledButton(
      onPressed: () => openRefundAccount(context, store),
      child: const Text('Nhập số tài khoản nhận tiền hoàn'),
    ),
  );
}

/// Where the accountant sends the student's refunds (slice 17 spec 4.8).
class RefundAccountScreen extends StatelessWidget {
  const RefundAccountScreen(this.store, {super.key});

  final StudentStore store;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Số tài khoản nhận hoàn')),
    body: ListenableBuilder(
      listenable: store,
      builder: (context, _) => StoreList(
        store,
        loaded: store.missingAccount || store.refundAccount != null,
        children: () => [_AccountForm(store, store.refundAccount)],
      ),
    ),
  );
}

class _AccountForm extends StatefulWidget {
  const _AccountForm(this.store, this.account);

  final StudentStore store;

  /// Read once, when the form opens: a reload must not change what is being typed.
  final RefundAccount? account;

  @override
  State<_AccountForm> createState() => _AccountFormState();
}

class _AccountFormState extends State<_AccountForm> {
  late String? _bin = widget.account?.bankBin;
  late String _number = widget.account?.accountNo ?? '';
  late String _holder = widget.account?.holderName ?? '';

  bool get _numberOk => RegExp(r'^\d{6,20}$').hasMatch(_number);

  Future<void> _pickBank() async {
    final bin = await Navigator.push(context, MaterialPageRoute<String>(builder: (_) => const _BankPicker()));
    if (bin != null && mounted) setState(() => _bin = bin);
  }

  Future<void> _save() async {
    final saved = await runWrite(
      context,
      () => widget.store.saveRefundAccount(bankBin: _bin!, accountNo: _number, holderName: _holder),
      'Đã lưu số tài khoản',
    );
    // Still mounted while it slides out after Back: a second pop would close the screen below.
    if (saved && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) {
    final ok = _bin != null && _numberOk && _holder.isNotEmpty && _holder.length <= 100;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 12,
      children: [
        const Text('Kế toán chuyển tiền cọc và tiền phòng được hoàn vào tài khoản này. Hãy kiểm tra kỹ trước khi lưu.'),
        OutlinedButton.icon(
          onPressed: _pickBank,
          icon: const Icon(Icons.account_balance_outlined),
          label: Text(_bin == null ? 'Chọn ngân hàng' : bankName(_bin!)),
        ),
        TextFormField(
          initialValue: _number,
          keyboardType: TextInputType.number,
          decoration: InputDecoration(
            border: const OutlineInputBorder(),
            labelText: 'Số tài khoản',
            errorText: _number.isEmpty || _numberOk ? null : 'Số tài khoản gồm 6 đến 20 chữ số',
          ),
          onChanged: (text) => setState(() => _number = text.replaceAll(RegExp(r'\s'), '')),
        ),
        TextFormField(
          initialValue: _holder,
          textCapitalization: TextCapitalization.characters,
          decoration: InputDecoration(
            border: const OutlineInputBorder(),
            labelText: 'Tên chủ tài khoản',
            errorText: _holder.length <= 100 ? null : 'Tên dài nhất 100 ký tự',
          ),
          onChanged: (text) => setState(() => _holder = text.trim()),
        ),
        FilledButton(onPressed: ok && !widget.store.busy ? _save : null, child: const Text('Lưu')),
      ],
    );
  }
}

/// Every bank with a search box; pops with the BIN chosen.
class _BankPicker extends StatefulWidget {
  const _BankPicker();

  @override
  State<_BankPicker> createState() => _BankPickerState();
}

class _BankPickerState extends State<_BankPicker> {
  List<Bank> _found = banks;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Ngân hàng')),
    body: Column(
      children: [
        Padding(
          padding: const EdgeInsets.all(16),
          child: TextField(
            autofocus: true,
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              prefixIcon: Icon(Icons.search),
              labelText: 'Tìm ngân hàng',
            ),
            onChanged: (text) => setState(() => _found = findBanks(text)),
          ),
        ),
        Expanded(
          child: _found.isEmpty
              ? const Text('Không tìm thấy ngân hàng nào')
              : ListView.builder(
                  itemCount: _found.length,
                  itemBuilder: (context, i) => ListTile(
                    title: Text(_found[i].shortName),
                    subtitle: Text(_found[i].name),
                    onTap: () => Navigator.pop(context, _found[i].bin),
                  ),
                ),
        ),
      ],
    ),
  );
}
