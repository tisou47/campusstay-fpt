/// What the app reads from the backend's answers; fields it does not use are left out.
/// Statuses stay strings, so a value added later by the backend cannot break reading.
library;

import 'format.dart';

typedef Json = Map<String, dynamic>;

DateTime? _time(dynamic v) => v == null ? null : DateTime.parse(v as String);

List<T> _list<T>(dynamic v, T Function(Json) read) => [for (final i in v as List) read(i as Json)];

class ClockInfo {
  ClockInfo.fromJson(Json j) : now = DateTime.parse(j['now']), demo = j['demo'];

  final DateTime now;
  final bool demo;
}

class Student {
  Student.fromJson(Json j)
    : studentCode = j['studentCode'],
      fullName = j['fullName'],
      email = j['email'],
      gender = j['gender'],
      cohort = j['cohort'],
      major = j['major'],
      academicStatus = j['academicStatus'];

  final String studentCode;
  final String fullName;
  final String email;
  final String gender;
  final String? cohort;
  final String? major;
  final String academicStatus;
}

/// The credit score and what took points off, newest first.
class Credit {
  Credit.fromJson(Json j)
    : score = j['score'],
      start = j['start'],
      minToRegister = j['minToRegister'],
      violations = _list(j['violations'], Violation.fromJson);

  final int score;
  final int start;
  final int minToRegister;
  final List<Violation> violations;
}

class Violation {
  Violation.fromJson(Json j)
    : occurredOn = j['occurredOn'],
      content = j['content'],
      points = j['points'],
      cancelled = j['cancelled'],
      cancelledAt = _time(j['cancelledAt']),
      cancelReason = j['cancelReason'];

  final String occurredOn;
  final String content;
  final int points;
  final bool cancelled;
  final DateTime? cancelledAt;
  final String? cancelReason;
}

class Survey {
  Survey.fromJson(Json j)
    : questions = _list(j['questions'], Question.fromJson),
      answers = {...?(j['answers'] as Json?)?.cast<String, int>()},
      updatedAt = _time(j['updatedAt']),
      missing = (j['missing'] as List).cast<String>();

  final List<Question> questions;
  final Map<String, int> answers;
  final DateTime? updatedAt;
  final List<String> missing;
}

class Question {
  Question.fromJson(Json j) : code = j['code'], text = j['text'], lowLabel = j['lowLabel'], highLabel = j['highLabel'];

  final String code;
  final String text;
  final String lowLabel;
  final String highLabel;
}

class Registration {
  Registration.fromJson(Json j)
    : now = DateTime.parse(j['now']),
      term = j['term'] == null ? null : Term.fromJson(j['term']),
      phase = j['phase'],
      phaseClosesAt = _time(j['phaseClosesAt']),
      nextOpensAt = _time(j['nextOpensAt']),
      eligible = j['eligible'],
      creditScore = j['creditScore'],
      creditMinToRegister = j['creditMinToRegister'],
      renewal = j['renewal'] == null ? null : Renewal.fromJson(j['renewal']),
      roomTypes = _list(j['roomTypes'], RoomType.fromJson),
      current = j['current'] == null ? null : Application.fromJson(j['current']),
      surveyDone = j['surveyDone'],
      moveInOn = j['moveInOn'];

  final DateTime now;
  final Term? term;
  final String phase;
  final DateTime? phaseClosesAt;
  final DateTime? nextOpensAt;
  final bool eligible;

  /// Null from a server older than the credit score.
  final int? creditScore;
  final int? creditMinToRegister;
  final Renewal? renewal;
  final List<RoomType> roomTypes;
  final Application? current;
  final bool surveyDone;

  /// Round 2 is the open window: prices count from this day. Null in round 1 and from an older server.
  final String? moveInOn;

  bool get lowCredit => creditScore != null && creditScore! < (creditMinToRegister ?? 0);

  /// Whether a renewer who lost the old bed may still take a new one now: only of that same room type (BR-DK-03).
  bool get oldTypeOpen => roomTypes.any((t) => t.id == renewal?.roomTypeId);
}

class Term {
  Term.fromJson(Json j) : id = j['id'], name = j['name'], registrationOpenAt = _time(j['registrationOpenAt']);

  final int id;
  final String name;
  final DateTime? registrationOpenAt;
}

class Renewal {
  Renewal.fromJson(Json j)
    : eligible = j['eligible'],
      bedLabel = j['bedLabel'],
      roomTypeId = j['roomTypeId'],
      roomTypeName = j['roomTypeName'],
      price = j['price'],
      reason = j['reason'];

  final bool eligible;
  final String bedLabel;
  final int roomTypeId;
  final String roomTypeName;
  final num? price;
  final String? reason;
}

class RoomType {
  RoomType.fromJson(Json j)
    : id = j['id'],
      name = j['name'],
      capacity = j['capacity'],
      hasAirConditioner = j['hasAirConditioner'],
      description = j['description'],
      price = j['price'],
      remaining = j['remaining'];

  final int id;
  final String name;
  final int capacity;
  final bool hasAirConditioner;
  final String? description;
  final num price;
  final int remaining;
}

class Application {
  Application.fromJson(Json j)
    : id = j['id'],
      type = j['type'],
      roomTypeName = j['roomTypeName'],
      price = j['price'],
      bedLabel = j['bedLabel'],
      status = j['status'],
      holdExpiresAt = DateTime.parse(j['holdExpiresAt']),
      note = j['note'],
      group = j['group'] == null ? null : Group.fromJson(j['group']),
      moveInOn = j['moveInOn'];

  final int id;
  final String type;
  final String roomTypeName;
  final num? price;
  final String? bedLabel;
  final String status;
  final DateTime holdExpiresAt;
  final String? note;
  final Group? group;

  /// Round-2 move-in day; null in round 1.
  final String? moveInOn;

  bool get pending => status == 'PENDING_PAYMENT';
}

class Group {
  Group.fromJson(Json j) : code = j['code'], members = _list(j['members'], Member.fromJson);

  final String code;
  final List<Member> members;
}

class Member {
  Member.fromJson(Json j)
    : studentCode = j['studentCode'],
      fullName = j['fullName'],
      leader = j['leader'],
      status = j['status'];

  final String studentCode;
  final String fullName;
  final bool leader;
  final String status;
}

class Invoice {
  Invoice.fromJson(Json j)
    : id = j['id'],
      code = j['code'],
      termName = j['termName'],
      applicationId = j['applicationId'],
      amount = j['amount'],
      paidAmount = j['paidAmount'],
      remaining = j['remaining'],
      status = j['status'],
      dueAt = _time(j['dueAt']),
      lines = _list(j['lines'], (l) => (description: l['description'] as String, amount: l['amount'] as num)),
      payment = j['payment'] == null ? null : Payment.fromJson(j['payment']),
      transactions = _list(j['transactions'], Transaction.fromJson),
      note = j['note'],
      utility = _list(j['utility'], Utility.fromJson),
      canReport = j['canReport'] ?? false,
      report = j['report'] == null ? null : PaymentReport.fromJson(j['report']);

  final int id;
  final String code;
  final String termName;
  final int? applicationId;
  final num amount;
  final num paidAmount;
  final num remaining;
  final String status;
  final DateTime? dueAt;
  final List<({String description, num amount})> lines;

  /// How to pay what is still owed; null once nothing is owed or the invoice is cancelled.
  final Payment? payment;
  final List<Transaction> transactions;
  final String? note;
  final List<Utility> utility;

  /// The student may say they transferred the money; false from an older server.
  final bool canReport;

  /// The latest such report; null when none, or from an older server.
  final PaymentReport? report;
}

class Payment {
  Payment.fromJson(Json j)
    : accountNo = j['accountNo'],
      accountName = j['accountName'],
      content = j['content'],
      amount = j['amount'],
      qrUrl = j['qrUrl'];

  final String accountNo;
  final String accountName;
  final String content;
  final num amount;
  final String qrUrl;
}

class Transaction {
  Transaction.fromJson(Json j)
    : amount = j['amount'],
      receivedAt = DateTime.parse(j['receivedAt']),
      result = j['result'],
      refundDue = j['refundDue'],
      refundedAmount = j['refundedAmount'];

  final num amount;
  final DateTime receivedAt;
  final String result;
  final num refundDue;
  final num refundedAmount;
}

/// One room of a utility invoice: how the student's amount was computed.
class Utility {
  Utility.fromJson(Json j)
    : room = j['room'],
      elecUsed = j['elecUsed'],
      elecQuota = j['elecQuota'],
      elecExcess = j['elecExcess'],
      elecPrice = j['elecPrice'],
      waterUsed = j['waterUsed'],
      waterQuota = j['waterQuota'],
      waterExcess = j['waterExcess'],
      waterPrice = j['waterPrice'],
      roomTotal = j['roomTotal'],
      nights = j['nights'],
      roomNights = j['roomNights'],
      amount = j['amount'];

  final String room;
  final num elecUsed;
  final num elecQuota;
  final num elecExcess;
  final num elecPrice;
  final num waterUsed;
  final num waterQuota;
  final num waterExcess;
  final num waterPrice;
  final num roomTotal;
  final num nights;
  final num roomNights;
  final num amount;
}

class MyRoom {
  MyRoom.fromJson(Json j)
    : termName = j['termName'],
      status = j['status'],
      buildingName = j['buildingName'],
      roomNumber = j['roomNumber'],
      floor = j['floor'],
      bedLabel = j['bedLabel'],
      roomTypeName = j['roomTypeName'],
      roommates = _list(j['roommates'], Roommate.fromJson),
      bookingStatus = j['bookingStatus'],
      checkInDate = j['checkInDate'],
      history = _list(j['history'], Stay.fromJson);

  final String? termName;
  final String status;
  final String? buildingName;
  final String? roomNumber;
  final int? floor;
  final String? bedLabel;
  final String? roomTypeName;
  final List<Roommate> roommates;
  final String? bookingStatus;
  final String? checkInDate;

  /// Every bed of the term, oldest first; more than one after a transfer.
  final List<Stay> history;
}

class Roommate {
  Roommate.fromJson(Json j)
    : fullName = j['fullName'],
      studentCode = j['studentCode'],
      cohort = j['cohort'],
      major = j['major'];

  final String fullName;
  final String studentCode;
  final String? cohort;
  final String? major;
}

class Stay {
  Stay.fromJson(Json j)
    : room = j['room'],
      status = j['status'],
      checkInDate = j['checkInDate'],
      checkOutDate = j['checkOutDate'],
      note = j['note'];

  final String room;
  final String status;
  final String? checkInDate;
  final String? checkOutDate;
  final String? note;
}

/// One booking and what the student may do with it now; the server decides, the app only shows.
class MyStay {
  MyStay.fromJson(Json j)
    : bookingId = j['bookingId'],
      termName = j['termName'],
      startDate = j['startDate'],
      room = j['room'],
      bedLabel = j['bedLabel'],
      status = j['status'],
      checkInDate = j['checkInDate'],
      checkOutDate = j['checkOutDate'],
      checkInFrom = j['checkInFrom'],
      checkInAllowed = j['checkInAllowed'],
      rollsOver = j['rollsOver'],
      renewedSameBed = j['renewedSameBed'],
      reportDueAt = _time(j['reportDueAt']),
      reviewDueAt = _time(j['reviewDueAt']),
      disputedAt = _time(j['disputedAt']),
      disputed = j['disputed'],
      sharedDamages = _list(j['sharedDamages'], SharedDamage.fromJson),
      termination = j['termination'] == null ? null : Termination.fromJson(j['termination']),
      checkInDeadline = j['checkInDeadline'],
      lateCheckIn = j['lateCheckIn'] == null ? null : LateCheckIn.fromJson(j['lateCheckIn']);

  final int bookingId;
  final String termName;
  final String startDate;
  final String room;
  final String bedLabel;
  final String status;
  final String? checkInDate;
  final String? checkOutDate;
  final String checkInFrom;
  final bool checkInAllowed;

  /// Same bed as now: the system checks this booking in by itself.
  final bool rollsOver;

  /// The same renewal, seen from the booking lived in now.
  final bool renewedSameBed;

  /// Null when there is no check-in record to send, or no statement to answer.
  final DateTime? reportDueAt;
  final DateTime? reviewDueAt;

  /// Anyone's dispute, a roommate's too: the statement waits for the manager.
  final DateTime? disputedAt;

  /// This student's own dispute.
  final bool disputed;
  final List<SharedDamage> sharedDamages;

  /// Null unless a decision to leave the dorm is in force.
  final Termination? termination;

  /// The last day to check in; null when not ASSIGNED, when the bed rolls over, or from an older server.
  final String? checkInDeadline;

  /// Null unless ASSIGNED, or from an older server.
  final LateCheckIn? lateCheckIn;

  /// The decision still to act on: null once the student has checked out.
  Termination? get mustLeave => status == 'CHECKED_IN' || status == 'OVERSTAY' ? termination : null;

  bool canDisputeStatement(DateTime? now) => !disputed && reviewDueAt != null && _before(now, reviewDueAt!);
}

/// An unknown [now] leaves it to the server to say no.
bool _before(DateTime? now, DateTime due) => now == null || now.isBefore(due);

/// The student must leave the dorm by the end of [leaveBy].
class Termination {
  Termination.fromJson(Json j) : reason = j['reason'], note = j['note'], leaveBy = j['leaveBy'], overdue = j['overdue'];

  final String reason;
  final String note;
  final String leaveBy;
  final bool overdue;

  String get title => overdue
      ? 'Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay'
      : 'Bạn phải rời ký túc xá trước hết ngày ${formatDate(leaveBy)}';
}

/// This student's share of something a leaving roommate's room check found broken.
class SharedDamage {
  SharedDamage.fromJson(Json j)
    : itemName = j['itemName'],
      total = j['total'],
      amount = j['amount'],
      dueAt = DateTime.parse(j['dueAt']),
      disputed = j['disputed'];

  final String itemName;
  final num total;
  final num amount;
  final DateTime dueAt;

  /// This student's own dispute, not another roommate's.
  final bool disputed;

  bool canDispute(DateTime? now) => !disputed && _before(now, dueAt);
}

/// What a check-out settles.
class Settlement {
  Settlement.fromJson(Json j)
    : deposit = j['depositAmount'],
      damage = j['damageAmount'],
      unpaidUtility = j['unpaidUtilityAmount'],
      roomRefund = j['roomRefundAmount'],
      received = j['roomRefundAmount'] + j['refundAmount'],
      continuing = j['continuing'],
      changedItems = (j['changedItems'] as List).cast<String>(),
      // An old statement has no overstay fields.
      overstayDays = j['overstayDays'] ?? 0,
      overstay = j['overstayAmount'] ?? 0,
      invoiced = j['damageInvoiceAmount'] + (j['overstayInvoiceAmount'] ?? 0);

  final num deposit;
  final num damage;
  final num unpaidUtility;
  final num roomRefund;
  final num received;

  /// Stays next term too, so the deposit is kept.
  final bool continuing;

  /// Codes of the items that were fine at check-in and are not now.
  final List<String> changedItems;
  final int overstayDays;
  final num overstay;
  final num invoiced;
}

class StudentSettlement {
  StudentSettlement.fromJson(Json j)
    : settled = j['finalSettlement'] != null,
      current = Settlement.fromJson(j['finalSettlement'] ?? j['statement']),
      _items = _list(j['items'], RecordItem.fromJson),
      photoIds = (j['photoIds'] as List).cast<String>(),
      // An older server does not send it.
      _waived = (j['waivedItems'] as List? ?? const []).cast<String>();

  final bool settled;

  /// The final one once [settled].
  final Settlement current;
  final List<RecordItem> _items;

  /// Taken by staff at the room check.
  final List<String> photoIds;

  /// Codes of the items the manager let go.
  final List<String> _waived;

  Iterable<RecordItem> get charged => _items.where((i) => current.changedItems.contains(i.code));

  bool waived(RecordItem item) => _waived.contains(item.code);
}

/// What a record must tick, and how many photos it may have.
class Catalog {
  Catalog.fromJson(Json j)
    : minOverviewPhotos = j['minOverviewPhotos'],
      maxPhotos = j['maxPhotos'],
      items = _list(j['items'], CatalogItem.fromJson);

  final int minOverviewPhotos;
  final int maxPhotos;
  final List<CatalogItem> items;
}

class CatalogItem {
  CatalogItem.fromJson(Json j)
    : code = j['code'],
      name = j['name'],
      category = j['category'],
      scope = j['scope'],
      condition = j['condition'] ?? 'OK';

  final String code;
  final String name;
  final String category;
  final String scope;

  /// What the register says now.
  final String condition;
}

/// What the student may report as broken: a thing of their bed, or one the room shares.
class MyAsset {
  MyAsset.fromJson(Json j) : id = j['id'], name = j['name'], scope = j['scope'], requestCategory = j['requestCategory'];

  final int id;
  final String name;
  final String scope;

  /// The report type this thing suggests; null from an older server.
  final String? requestCategory;
}

class InspectionRecord {
  InspectionRecord.fromJson(Json j)
    : kind = j['kind'],
      items = _list(j['items'], RecordItem.fromJson),
      photoIds = (j['photoIds'] as List).cast<String>(),
      itemPhotos = (j['itemPhotos'] as Json).map((code, ids) => MapEntry(code, (ids as List).cast<String>())),
      note = j['note'],
      createdAt = DateTime.parse(j['createdAt']),
      autoAccepted = j['autoAccepted'];

  final String kind;
  final List<RecordItem> items;

  /// All of them; [itemPhotos] says which belong to an item.
  final List<String> photoIds;
  final Map<String, List<String>> itemPhotos;
  final String? note;
  final DateTime createdAt;

  /// Nobody sent it in time: the system closed it as "everything OK".
  final bool autoAccepted;

  List<String> get overviewPhotoIds {
    final ofItems = {for (final ids in itemPhotos.values) ...ids};
    return photoIds.where((id) => !ofItems.contains(id)).toList();
  }
}

class RecordItem {
  RecordItem.fromJson(Json j) : code = j['code'], name = j['name'], condition = j['condition'], note = j['note'];

  final String code;
  final String name;
  final String condition;
  final String? note;
}

/// [at] is null for a step not reached.
typedef RefundStep = ({String code, String label, DateTime? at});

List<RefundStep> refundSteps(dynamic json) =>
    _list(json['steps'], (s) => (code: s['code'] as String, label: s['label'] as String, at: _time(s['at'])));

class RefundAccount {
  RefundAccount.fromJson(Json j) : bankBin = j['bankBin'], accountNo = j['accountNo'], holderName = j['holderName'];

  final String bankBin;
  final String accountNo;
  final String holderName;
}

/// A post on the bảng tin.
class Announcement {
  Announcement.fromJson(Json j)
    : id = j['id'],
      category = j['category'],
      title = j['title'],
      body = j['body'],
      pinned = j['pinned'],
      read = j['read'],
      createdAt = DateTime.parse(j['createdAt']);

  final int id;
  final String category;
  final String title;
  final String body;
  final bool pinned;
  final bool read;
  final DateTime createdAt;
}

class AppNotification {
  AppNotification.fromJson(Json j)
    : id = j['id'],
      title = j['title'],
      body = j['body'],
      read = j['read'],
      createdAt = DateTime.parse(j['createdAt']);

  final int id;
  final String title;
  final String body;
  final bool read;
  final DateTime createdAt;
}

/// A phiếu sửa chữa as the list shows it.
class MaintenanceRequest {
  MaintenanceRequest.fromJson(Json j)
    : id = j['id'],
      code = j['code'],
      roomLabel = j['roomLabel'],
      category = j['category'],
      urgency = j['urgency'],
      status = j['status'],
      description = j['description'],
      reporterName = j['reporterName'],
      createdAt = DateTime.parse(j['createdAt']),
      confirmBy = _time(j['confirmBy']),
      asset = j['assetName'] == null ? null : '${j['assetName']} · ${j['assetCode']}';

  final int id;
  final String code;
  final String roomLabel;
  final String category;
  final String urgency;
  final String status;
  final String description;
  final String reporterName;
  final DateTime createdAt;
  final DateTime? confirmBy;

  /// Name and code of the broken thing, when the ticket names one.
  final String? asset;
}

class MaintenanceEvent {
  MaintenanceEvent.fromJson(Json j)
    : at = DateTime.parse(j['at']),
      actorLabel = j['actorLabel'],
      kind = j['kind'],
      note = j['note'];

  final DateTime at;
  final String actorLabel;
  final String kind;
  final String? note;
}

/// One ticket with its history; [actions] are what this student may do now (CANCEL, CONFIRM, REOPEN).
class MaintenanceDetail {
  MaintenanceDetail.fromJson(Json j)
    : request = MaintenanceRequest.fromJson(j['request']),
      photoIds = [for (final id in j['photoIds'] as List) id as String],
      events = [for (final e in j['events'] as List) MaintenanceEvent.fromJson(e)],
      actions = [for (final a in j['actions'] as List) a as String];

  final MaintenanceRequest request;
  final List<String> photoIds;
  final List<MaintenanceEvent> events;
  final List<String> actions;
}

/// One room-change request (MOVE or SWAP); [incoming]: this student was invited. [actions]: CANCEL, ACCEPT, DECLINE.
class RoomChange {
  RoomChange.fromJson(Json j)
    : this._(j['request'], j['incoming'], [for (final a in j['actions'] as List) a as String]);

  RoomChange._(Json r, this.incoming, this.actions)
    : id = r['id'],
      code = r['code'],
      kind = r['kind'],
      status = r['status'],
      studentCode = r['studentCode'],
      studentName = r['studentName'],
      bedLabel = r['bedLabel'],
      partnerCode = r['partnerCode'],
      partnerName = r['partnerName'],
      partnerBedLabel = r['partnerBedLabel'],
      wantedRoomTypeName = r['wantedRoomTypeName'],
      reason = r['reason'],
      respondBy = _time(r['respondBy']),
      decisionNote = r['decisionNote'],
      createdAt = DateTime.parse(r['createdAt']);

  final int id;
  final String code;
  final String kind;
  final String status;
  final String studentCode;
  final String studentName;
  final String bedLabel;
  final String? partnerCode;

  /// Hidden from the sender until the invited student agrees; so is the bed.
  final String? partnerName;
  final String? partnerBedLabel;
  final String? wantedRoomTypeName;
  final String reason;
  final DateTime? respondBy;
  final String? decisionNote;
  final DateTime createdAt;
  final bool incoming;
  final List<String> actions;
}

class RoomTypeDiff {
  RoomTypeDiff.fromJson(Json j) : roomTypeId = j['roomTypeId'], name = j['name'], price = j['price'], diff = j['diff'];

  final int roomTypeId;
  final String name;
  final num? price;
  final num diff;
}

class RoomChangeOptions {
  RoomChangeOptions.fromJson(Json j)
    : canSend = j['canSend'],
      blockedReason = j['blockedReason'],
      roomTypes = [for (final t in j['roomTypes'] as List) RoomTypeDiff.fromJson(t)];

  final bool canSend;
  final String? blockedReason;
  final List<RoomTypeDiff> roomTypes;
}

/// Checking in after the deadline: whether it may be asked for, the days allowed, and the request if any.
class LateCheckIn {
  LateCheckIn.fromJson(Json j)
    : canRequest = j['canRequest'],
      earliest = j['earliest'],
      latest = j['latest'],
      status = j['status'],
      requestedOn = j['requestedOn'],
      approvedOn = j['approvedOn'],
      decisionNote = j['decisionNote'];

  final bool canRequest;
  final String? earliest;
  final String? latest;

  /// PENDING, APPROVED, REJECTED, or null when none was asked for.
  final String? status;
  final String? requestedOn;
  final String? approvedOn;
  final String? decisionNote;
}

/// "Tôi đã chuyển khoản": what the student reported and what the manager found.
class PaymentReport {
  PaymentReport.fromJson(Json j)
    : status = j['status'],
      amount = j['amount'],
      transferredOn = j['transferredOn'],
      reference = j['reference'],
      rejectReason = j['rejectReason'];

  /// WAITING, RECEIVED or REJECTED.
  final String status;
  final num amount;
  final String transferredOn;
  final String? reference;
  final String? rejectReason;
}

/// GET /me/privacy: the notice version to read, whether it was, the latest request to erase, and what blocks one.
class Privacy {
  Privacy.fromJson(Json j)
    : noticeVersion = j['noticeVersion'],
      readVersion = j['readVersion'],
      readAt = _time(j['readAt']),
      erasure = j['erasure'] == null ? null : Erasure.fromJson(j['erasure']),
      blockers = [for (final b in j['blockers'] as List) b as String];

  final String noticeVersion;
  final String? readVersion;
  final DateTime? readAt;
  final Erasure? erasure;
  final List<String> blockers;

  bool get read => readVersion == noticeVersion && readAt != null;
}

class Erasure {
  Erasure.fromJson(Json j) : status = j['status'], note = j['note'];

  /// PENDING or REJECTED.
  final String status;
  final String? note;
}

/// GET /me/family-days: a day the student may see, with their registration if any.
class FamilyDay {
  FamilyDay.fromJson(Json j)
    : id = j['id'],
      title = j['title'],
      area = j['area'],
      note = j['note'],
      heldOn = j['heldOn'],
      buildingCodes = [for (final b in j['buildingCodes'] as List) b as String],
      registrationClosesAt = DateTime.parse(j['registrationClosesAt']),
      maxGuests = j['maxGuests'],
      cancelReason = j['cancelReason'],
      canRegister = j['canRegister'],
      slots = [for (final s in j['slots'] as List) FamilySlot.fromJson(s)],
      registration = j['registration'] == null ? null : FamilyRegistration.fromJson(j['registration']);

  final int id;
  final String title;
  final String area;
  final String? note;
  final String heldOn;
  final List<String> buildingCodes;
  final DateTime registrationClosesAt;
  final int maxGuests;
  final String? cancelReason;
  final bool canRegister;
  final List<FamilySlot> slots;
  final FamilyRegistration? registration;
}

class FamilySlot {
  FamilySlot.fromJson(Json j)
    : id = j['id'],
      startsAt = DateTime.parse(j['startsAt']),
      endsAt = DateTime.parse(j['endsAt']),
      remaining = j['remaining'];

  final int id;
  final DateTime startsAt;
  final DateTime endsAt;
  final int remaining;
}

class FamilyRegistration {
  FamilyRegistration.fromJson(Json j)
    : startsAt = DateTime.parse(j['startsAt']),
      endsAt = DateTime.parse(j['endsAt']),
      canCancel = j['canCancel'],
      guests = [for (final g in j['guests'] as List) FamilyGuest.fromJson(g)];

  final DateTime startsAt;
  final DateTime endsAt;
  final bool canCancel;
  final List<FamilyGuest> guests;
}

/// Name, relationship and birth year are null once purged.
class FamilyGuest {
  FamilyGuest.fromJson(Json j)
    : fullName = j['fullName'],
      relationship = j['relationship'],
      birthYear = j['birthYear'],
      status = j['status'];

  final String? fullName;
  final String? relationship;
  final int? birthYear;

  /// NOT_ARRIVED, INSIDE, OVERDUE, LEFT or NO_SHOW.
  final String status;
}
