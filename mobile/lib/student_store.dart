import 'dart:async';

import 'package:flutter/widgets.dart';

import 'api_client.dart';
import 'format.dart';
import 'models.dart';

const _registration = '/me/registration';
const _invoices = '/me/invoices';
const _pollEvery = Duration(seconds: 5);

/// Everything the screens show, for one login: created after it, disposed at logout. The only place that reloads
/// data, asks again while money is awaited, and sends writes.
class StudentStore extends ChangeNotifier with WidgetsBindingObserver {
  StudentStore(this._api) {
    WidgetsBinding.instance.addObserver(this);
    refreshAll();
  }

  final ApiClient _api;

  // Null until loaded.
  Registration? registration;
  List<Invoice>? invoices;
  MyRoom? room;
  Survey? survey;
  Student? profile;
  ClockInfo? clock;
  ServerClock? serverClock;

  /// A write is being sent: no second one may start.
  bool busy = false;

  /// Why some data could not be (re)loaded, until it can.
  ApiException? get error => _failed.values.firstOrNull;

  final _failed = <String, ApiException>{};
  final _latest = <String, int>{};
  Timer? _poll;
  int? _watchedInvoice;
  bool _background = false;
  bool _disposed = false;

  Future<void> refreshAll() => _refresh([
    _load(_registration, _setRegistration),
    _load(_invoices, _setInvoices),
    _load('/me/room', (j) => room = MyRoom.fromJson(j)),
    _load('/me/survey', (j) => survey = Survey.fromJson(j)),
    _load('/me/profile', (j) => profile = Student.fromJson(j)),
    _load('/clock', (j) {
      clock = ClockInfo.fromJson(j);
      serverClock = ServerClock(clock!.now);
    }),
  ]);

  Future<void> refreshPayment() async {
    final waiting = _awaitingPayment;
    await _refresh([_load(_registration, _setRegistration), _load(_invoices, _setInvoices)]);
    if (waiting && !_awaitingPayment && !_disposed) await refreshAll(); // paid or expired: the rest changed too
  }

  Future<bool> hold(int roomTypeId, Map<String, Object>? group) => _write('POST', '/me/applications', {
    'type': 'NEW',
    'termId': registration!.term!.id,
    'roomTypeId': roomTypeId,
    'group': ?group,
  });

  Future<bool> renew() => _write('POST', '/me/applications', {'type': 'RENEWAL', 'termId': registration!.term!.id});

  Future<bool> cancel(int id) => _write('POST', '/me/applications/$id/cancel');

  /// [group] is `{create: true}` or `{code: …}`.
  Future<bool> joinGroup(int id, Map<String, Object> group) => _write('POST', '/me/applications/$id/group', group);

  Future<bool> leaveGroup(int id) => _write('DELETE', '/me/applications/$id/group');

  Future<bool> saveSurvey(Map<String, int> answers) => _write('PUT', '/me/survey', {'answers': answers});

  /// Asks again every 5 s while this invoice is open on screen and still owed.
  void watchInvoice(int id) {
    _watchedInvoice = id;
    _schedulePoll();
  }

  void unwatchInvoice() {
    _watchedInvoice = null;
    _schedulePoll();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.hidden || state == AppLifecycleState.paused) {
      _background = true;
      _schedulePoll();
    } else if (state == AppLifecycleState.resumed && _background) {
      _background = false;
      refreshAll();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    _poll?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  void _setRegistration(dynamic json) {
    registration = Registration.fromJson(json);
    serverClock = ServerClock(registration!.now);
  }

  void _setInvoices(dynamic json) => invoices = [for (final i in json as List) Invoice.fromJson(i)];

  bool get _awaitingPayment => registration?.current?.pending ?? false;

  bool get _watchedOwed => invoices?.any((i) => i.id == _watchedInvoice && i.payment != null) ?? false;

  void _schedulePoll() {
    _poll?.cancel();
    if (_disposed || _background || !(_awaitingPayment || _watchedOwed)) return;
    _poll = Timer(_pollEvery, refreshPayment);
  }

  Future<void> _refresh(List<Future<void>> loads) async {
    await Future.wait(loads);
    if (_disposed) return;
    _schedulePoll();
    notifyListeners();
  }

  /// Failures go to [error]. An answer overtaken by a newer request for the same path is dropped.
  Future<void> _load(String path, void Function(dynamic json) apply) async {
    final mine = _latest[path] = (_latest[path] ?? 0) + 1;
    ApiException? failure;
    dynamic json;
    try {
      json = await _api.get(path);
    } on ApiException catch (e) {
      failure = e;
    }
    if (_disposed || _latest[path] != mine) return;
    try {
      if (failure == null) apply(json);
    } catch (_) {
      failure = const ApiException.unreadable();
    }
    if (failure == null) {
      _failed.remove(path);
    } else {
      _failed[path] = failure;
    }
  }

  /// Sends once, then reloads whatever the outcome: a write that failed on the way may still have happened.
  /// False when another write is running; throws [ApiException] when it fails.
  Future<bool> _write(String method, String path, [Object? body]) async {
    if (busy) return false;
    busy = true;
    notifyListeners();
    try {
      await _api.send(method, path, body);
      return true;
    } finally {
      if (!_disposed) await refreshAll();
      if (!_disposed) {
        // Never act again on a state that may be out of date.
        if (_failed.containsKey(_registration)) registration = null;
        busy = false;
        notifyListeners();
      }
    }
  }
}
