import 'package:material_ui/material_ui.dart';

import '../models.dart';
import '../student_store.dart';
import '../widgets.dart';

/// Opens the survey; it must be loaded.
void openSurvey(BuildContext context, StudentStore store) =>
    Navigator.push(context, MaterialPageRoute<void>(builder: (_) => SurveyScreen(store, store.survey!)));

class SurveyScreen extends StatefulWidget {
  const SurveyScreen(this.store, this.survey, {super.key});

  final StudentStore store;

  /// As it was when opened: a reload meanwhile must not change the questions under the student's answers.
  final Survey survey;

  @override
  State<SurveyScreen> createState() => _SurveyScreenState();
}

class _SurveyScreenState extends State<SurveyScreen> {
  late final _answers = {...widget.survey.answers};
  late final _keys = {for (final q in widget.survey.questions) q.code: GlobalKey()};
  bool _showMissing = false;

  Future<void> _save() async {
    final missing = widget.survey.questions.where((q) => !_answers.containsKey(q.code));
    if (missing.isNotEmpty) {
      setState(() => _showMissing = true);
      await Scrollable.ensureVisible(
        _keys[missing.first.code]!.currentContext!,
        duration: const Duration(milliseconds: 300),
      );
      return;
    }
    // Only the questions on screen: one switched off since must not be sent back.
    final answers = {for (final q in widget.survey.questions) q.code: _answers[q.code]!};
    final saved = await runWrite(context, () => widget.store.saveSurvey(answers), 'Đã lưu câu trả lời');
    // Still mounted while it slides out after Back: a second pop would close the home screen.
    if (saved && mounted && ModalRoute.of(context)!.isCurrent) Navigator.pop(context);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const ScreenTitle('Khảo sát')),
    body: SingleChildScrollView(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 12,
        children: [
          const Text(
            'Chọn một mức từ 1 đến 5 cho mỗi câu. Trả lời thật lòng giúp KTX xếp bạn ở cùng người hợp thói quen.',
          ),
          for (final (i, q) in widget.survey.questions.indexed) _question(i + 1, q),
          ListenableBuilder(
            listenable: widget.store,
            builder: (context, _) =>
                FilledButton(onPressed: widget.store.busy ? null : _save, child: const Text('Lưu câu trả lời')),
          ),
        ],
      ),
    ),
  );

  Widget _question(int number, Question q) {
    final survey = widget.survey;
    final isNew = survey.updatedAt != null && survey.missing.contains(q.code);
    final answer = _answers[q.code];
    return Section(
      key: _keys[q.code],
      children: [
        Text('$number. ${q.text}${isNew ? ' (câu mới)' : ''}', style: Theme.of(context).textTheme.titleMedium),
        SegmentedButton<int>(
          segments: [for (var level = 1; level <= 5; level++) ButtonSegment(value: level, label: Text('$level'))],
          selected: {?answer},
          emptySelectionAllowed: true,
          showSelectedIcon: false,
          onSelectionChanged: (s) {
            if (s.isNotEmpty) setState(() => _answers[q.code] = s.single);
          },
        ),
        Text('1 = ${q.lowLabel}'),
        Text('5 = ${q.highLabel}'),
        if (_showMissing && answer == null)
          Text('Hãy chọn một mức', style: TextStyle(color: Theme.of(context).colorScheme.error)),
      ],
    );
  }
}
