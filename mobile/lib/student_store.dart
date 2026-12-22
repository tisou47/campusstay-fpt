import 'dart:async';
import 'dart:typed_data';

import 'package:flutter/widgets.dart';

import 'api_client.dart';
import 'format.dart';
import 'models.dart';
import 'photo_stamp.dart';
import 'record_draft.dart';

const _registration = '/me/registration';
const _invoices = '/me/invoices';
const _stays = '/me/stays';
const _announcements = '/me/announcements';
const _notifications = '/me/notifications';
const _privacy = '/me/privacy';
const _familyDays = '/me/family-days';
const _parts = {
  _registration: 'đăng ký',
  _invoices: 'hóa đơn',
  '/me/room': 'phòng',
  _stays: 'phòng',
  _announcements: 'bảng tin',
  _notifications: 'thông báo',
  '/me/refund-account': 'số tài khoản nhận hoàn',
  '/me/refunds': 'tiền hoàn',
  '/me/survey': 'khảo sát',
  '/me/credit': 'điểm uy tín',
  '/me/profile': 'hồ sơ',
  '/clock': 'giờ máy chủ',
  _privacy: 'dữ liệu cá nhân',
  _familyDays: 'ngày gia đình',
};
const _pollEvery = Duration(seconds: 5);

/// One photo may be sent with it, before [expiresAt] of the server's clock.
typedef CaptureToken = ({String token, DateTime expiresAt});

/// Everything the screens show, for one login: created after it, disposed at logout. The only place that reloads
/// data, asks again while money is awaited, and sends writes.
class StudentStore extends ChangeNotifier with WidgetsBindingObserver {
  StudentStore(this._api, this.drafts) {
    WidgetsBinding.instance.addObserver(this);
    refreshAll();
  }

  final ApiClient _api;
  final DraftBox drafts;

  // Null until loaded.
  Registration? registration;
  List<Invoice>? invoices;
  MyRoom? room;

  /// Every booking, newest term first.
  List<MyStay>? stays;
  List<Announcement>? announcements;
  List<AppNotification>? notifications;
  RefundAccount? refundAccount;

  /// The server said there is none; false while unknown.
  bool missingAccount = false;
  bool _refundWaiting = false;
  Survey? survey;
  Credit? credit;
  Student? profile;
  ClockInfo? clock;
  ServerClock? serverClock;

  /// Null until loaded, and from an older server that has no privacy API.
  Privacy? privacy;

  /// Null until loaded, and from an older server that has no family days.
  List<FamilyDay>? familyDays;

  /// Posts and own notifications together.
  int get unread =>
      (announcements?.where((a) => !a.read).length ?? 0) + (notifications?.where((n) => !n.read).length ?? 0);

  MyStay? stay(int bookingId) => stays?.where((s) => s.bookingId == bookingId).firstOrNull;

  /// Money waits to be sent back, and there is nowhere to send it.
  bool get accountNeeded =>
      missingAccount &&
      (_refundWaiting || (invoices?.any((i) => i.transactions.any((t) => t.refundDue > t.refundedAmount)) ?? false));

  /// A write is being sent: no second one may start.
  bool busy = false;

  /// Why some data could not be (re)loaded, until it can.
  ApiException? get error => _failed.values.firstOrNull;

  /// What [error] is about: "hóa đơn, phòng", or "dữ liệu" when it is most of it.
  String get failedParts {
    final parts = {for (final path in _failed.keys) _parts[path]!};
    return parts.length > 3 ? 'dữ liệu' : parts.join(', ');
  }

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
    _load(_stays, (j) => stays = [for (final s in j as List) MyStay.fromJson(s)]),
    _load(_announcements, _setAnnouncements),
    _load(_notifications, _setNotifications),
    _load('/me/refund-account', (j) {
      refundAccount = j == null ? null : RefundAccount.fromJson(j);
      missingAccount = j == null;
    }),
    _load('/me/refunds', (j) => _refundWaiting = (j as List).any((r) => r['refundedAt'] == null)),
    _load('/me/survey', (j) => survey = Survey.fromJson(j)),
    _load('/me/credit', (j) => credit = Credit.fromJson(j)),
    _load('/me/profile', (j) => profile = Student.fromJson(j)),
    _load(_privacy, (j) => privacy = Privacy.fromJson(j), absent: () => privacy = null),
    _load(
      _familyDays,
      (j) => familyDays = [for (final d in j as List) FamilyDay.fromJson(d)],
      absent: () => familyDays = null,
    ),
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

  Future<bool> reportPayment(int invoiceId, Map<String, Object?> body) =>
      _write('POST', '/me/invoices/$invoiceId/payment-report', body);

  Future<bool> readNotice(String version) => _write('POST', '/me/privacy/notice', {'version': version});

  Future<bool> requestErasure(String? reason) => _write('POST', '/me/privacy/erasure', {'reason': reason});

  Future<bool> registerFamily(int dayId, Map<String, Object> body) =>
      _write('POST', '/me/family-days/$dayId/registration', body);

  Future<bool> cancelFamily(int dayId) => _write('DELETE', '/me/family-days/$dayId/registration');

  Future<bool> checkIn(int bookingId) => _write('POST', '/me/bookings/$bookingId/check-in');

  Future<bool> askLateCheckIn(int bookingId, String reason, String requestedOn) =>
      _write('POST', '/me/late-checkin', {'bookingId': bookingId, 'reason': reason, 'requestedOn': requestedOn});

  Future<bool> submitCheckIn(int bookingId, RecordDraft draft) =>
      _write('POST', '/me/bookings/$bookingId/inspections', {'kind': 'CHECK_IN', ...draft.toJson()});

  /// The record and the check-out are one request.
  Future<bool> checkOut(int bookingId, RecordDraft draft) =>
      _write('POST', '/me/bookings/$bookingId/check-out', draft.toJson());

  /// Settles the check-out now, as its statement says.
  Future<bool> accept(int bookingId) => _write('POST', '/me/bookings/$bookingId/settlement/accept');

  Future<bool> dispute(int bookingId, String reason) =>
      _write('POST', '/me/bookings/$bookingId/settlement/dispute', {'reason': reason});

  Future<bool> saveRefundAccount({required String bankBin, required String accountNo, required String holderName}) =>
      _write('PUT', '/me/refund-account', {'bankBin': bankBin, 'accountNo': accountNo, 'holderName': holderName});

  Future<void> markRead(int id) => _read(_notifications, _setNotifications, id);

  Future<void> readAnnouncement(int id) => _read(_announcements, _setAnnouncements, id);

  Future<void> _read(String list, void Function(dynamic) set, int id) async {
    try {
      await _api.send('POST', '$list/$id/read');
    } finally {
      if (!_disposed) await _refresh([_load(list, set)]);
    }
  }

  // Asked for by one screen and kept nowhere, least of all the door code.

  /// [message] says why there is no code.
  Future<({String? code, String? message})> doorCode() async {
    final json = await _api.get('/me/door-code');
    return (code: json['code'] as String?, message: json['message'] as String?);
  }

  /// The things of that stay's bed and room.
  Future<Catalog> catalog(int bookingId) async =>
      Catalog.fromJson(await _api.get('/me/inspection-items?bookingId=$bookingId'));

  Future<List<MyAsset>> assets() async => [for (final a in await _api.get('/me/assets') as List) MyAsset.fromJson(a)];

  Future<List<InspectionRecord>> records(int bookingId) async => [
    for (final r in await _api.get('/me/bookings/$bookingId/inspections') as List) InspectionRecord.fromJson(r),
  ];

  /// Null before the staff checked the room (or a check-out older than statements).
  Future<StudentSettlement?> settlement(int bookingId) async {
    try {
      return StudentSettlement.fromJson(await _api.get('/me/bookings/$bookingId/settlement'));
    } on ApiException catch (e) {
      if (e.code == 'INVALID_STATE') return null;
      rethrow;
    }
  }

  Future<List<RefundStep>> refundProgress(int bookingId) async =>
      refundSteps(await _api.get('/me/bookings/$bookingId/refund-progress'));

  Future<List<RoomChange>> roomChanges() async => [
    for (final r in await _api.get('/me/room-changes') as List) RoomChange.fromJson(r),
  ];

  Future<RoomChangeOptions> roomChangeOptions() async =>
      RoomChangeOptions.fromJson(await _api.get('/me/room-changes/options'));

  Future<bool> sendRoomChange(Map<String, Object> body) => _write('POST', '/me/room-changes', body);

  Future<bool> cancelRoomChange(int id) => _write('POST', '/me/room-changes/$id/cancel');

  Future<bool> acceptRoomChange(int id) => _write('POST', '/me/room-changes/$id/accept');

  Future<bool> declineRoomChange(int id) => _write('POST', '/me/room-changes/$id/decline');

  Future<List<MaintenanceRequest>> maintenance() async => [
    for (final r in await _api.get('/me/maintenance-requests') as List) MaintenanceRequest.fromJson(r),
  ];

  Future<MaintenanceDetail> maintenanceDetail(int id) async =>
      MaintenanceDetail.fromJson(await _api.get('/me/maintenance-requests/$id'));

  Future<bool> reportProblem(Map<String, Object> body) => _write('POST', '/me/maintenance-requests', body);

  Future<bool> cancelRequest(int id) => _write('POST', '/me/maintenance-requests/$id/cancel');

  Future<bool> confirmFixed(int id) => _write('POST', '/me/maintenance-requests/$id/confirm');

  Future<bool> reopenRequest(int id, String reason) =>
      _write('POST', '/me/maintenance-requests/$id/reopen', {'reason': reason});

  Future<CaptureToken> captureToken(int bookingId, String kind) async {
    final json = await _api.send('POST', '/me/capture-tokens', {'bookingId': bookingId, 'recordKind': kind});
    return (token: json['token'] as String, expiresAt: DateTime.parse(json['expiresAt']));
  }

  /// The id of the stored photo.
  Future<String> uploadPhoto(StampedPhoto photo, String token) async {
    final json = await _api.upload('/me/photos', file: photo.bytes, fields: {'token': token, 'sha256': photo.sha256});
    return json['id'] as String;
  }

  Future<Uint8List> photo(String id) => _api.bytes('/files/$id');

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

  void _setAnnouncements(dynamic json) => announcements = [for (final a in json as List) Announcement.fromJson(a)];

  void _setNotifications(dynamic json) => notifications = [for (final n in json as List) AppNotification.fromJson(n)];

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
  /// [absent]: what a 404 means for an API an older server does not have; it is then no failure.
  Future<void> _load(String path, void Function(dynamic json) apply, {void Function()? absent}) async {
    final mine = _latest[path] = (_latest[path] ?? 0) + 1;
    ApiException? failure;
    dynamic json;
    try {
      json = await _api.get(path);
    } on ApiException catch (e) {
      failure = e;
    }
    if (_disposed || _latest[path] != mine) return;
    if (failure?.status == 404 && absent != null) {
      absent();
      _failed.remove(path);
      return;
    }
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
        if (_failed.containsKey(_stays)) stays = null;
        busy = false;
        notifyListeners();
      }
    }
  }
}
