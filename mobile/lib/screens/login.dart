import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../api_client.dart';
import '../session.dart';
import '../widgets.dart';

const _resendSeconds = 60;

/// MSSV, then the 6-digit code from the email. The step survives Android killing the app while the student reads mail.
class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key, required this.session});

  final Session session;

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> with RestorationMixin {
  final _form = GlobalKey<FormState>();
  final _studentCode = TextEditingController();
  final _code = TextEditingController();

  /// The MSSV a code was sent for; null while still asking for it.
  final _sentTo = RestorableStringN(null);

  String? _error;
  bool _busy = false;
  int _wait = 0;
  Timer? _timer;

  @override
  String get restorationId => 'login';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) => registerForRestoration(_sentTo, 'sentTo');

  @override
  void dispose() {
    _timer?.cancel();
    _studentCode.dispose();
    _code.dispose();
    _sentTo.dispose();
    super.dispose();
  }

  Future<void> _run(Future<void> Function() call) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await call();
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _send(String studentCode) => _run(() async {
    await widget.session.requestOtp(studentCode);
    if (!mounted) return;
    setState(() {
      _sentTo.value = studentCode;
      _wait = _resendSeconds;
    });
    _timer?.cancel();
    _timer = Timer.periodic(const Duration(seconds: 1), (t) {
      setState(() => _wait--);
      if (_wait <= 0) t.cancel();
    });
  });

  void _submit() {
    if (_busy || !_form.currentState!.validate()) return;
    final sentTo = _sentTo.value;
    if (sentTo == null) {
      _send(_studentCode.text.trim().toUpperCase());
    } else {
      _run(() => widget.session.verifyOtp(sentTo, _code.text));
    }
  }

  @override
  Widget build(BuildContext context) {
    final sentTo = _sentTo.value;
    final notice = widget.session.notice;
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: Form(
              key: _form,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: 16,
                children: [
                  Text('CampusStay FPT', style: Theme.of(context).textTheme.headlineMedium),
                  if (_error != null)
                    Notice(NoticeKind.error, _error!)
                  else if (notice != null && sentTo == null)
                    Notice(NoticeKind.warning, notice),
                  ...sentTo == null ? _studentCodeStep() : _codeStep(sentTo),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  List<Widget> _studentCodeStep() => [
    TextFormField(
      key: const ValueKey('studentCode'),
      controller: _studentCode,
      decoration: const InputDecoration(labelText: 'MSSV', hintText: 'SE180123', border: OutlineInputBorder()),
      textCapitalization: TextCapitalization.characters,
      autocorrect: false,
      maxLength: 30,
      buildCounter: (_, {required currentLength, required isFocused, maxLength}) => null,
      validator: (v) => v!.trim().isEmpty ? 'Nhập MSSV' : null,
      onFieldSubmitted: (_) => _submit(),
    ),
    FilledButton(onPressed: _busy ? null : _submit, child: const Text('Gửi mã')),
  ];

  List<Widget> _codeStep(String sentTo) => [
    const Notice(
      NoticeKind.info,
      'Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn. Mã có hiệu lực 5 phút.',
    ),
    TextFormField(
      key: const ValueKey('code'),
      controller: _code,
      autofocus: true,
      decoration: InputDecoration(labelText: 'Mã 6 số cho $sentTo', border: const OutlineInputBorder()),
      keyboardType: TextInputType.number,
      inputFormatters: [FilteringTextInputFormatter.digitsOnly, LengthLimitingTextInputFormatter(6)],
      autofillHints: const [AutofillHints.oneTimeCode],
      validator: (v) => v!.length == 6 ? null : 'Mã gồm 6 chữ số',
      onFieldSubmitted: (_) => _submit(),
    ),
    FilledButton(onPressed: _busy ? null : _submit, child: const Text('Đăng nhập')),
    Wrap(
      alignment: WrapAlignment.spaceBetween,
      children: [
        TextButton(
          onPressed: _busy
              ? null
              : () => setState(() {
                  _sentTo.value = null;
                  _error = null;
                  _code.clear();
                }),
          child: const Text('Đổi MSSV'),
        ),
        TextButton(
          onPressed: _wait > 0 || _busy ? null : () => _send(sentTo),
          child: Text(_wait > 0 ? 'Gửi lại (${_wait}s)' : 'Gửi lại'),
        ),
      ],
    ),
  ];
}
