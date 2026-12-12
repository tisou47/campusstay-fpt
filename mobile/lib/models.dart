/// What the app reads from the backend's answers; fields it does not use are left out.
/// Statuses stay strings, so a value added later by the backend cannot break reading.
library;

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
      renewal = j['renewal'] == null ? null : Renewal.fromJson(j['renewal']),
      roomTypes = _list(j['roomTypes'], RoomType.fromJson),
      current = j['current'] == null ? null : Application.fromJson(j['current']),
      surveyDone = j['surveyDone'];

  final DateTime now;
  final Term? term;
  final String phase;
  final DateTime? phaseClosesAt;
  final DateTime? nextOpensAt;
  final bool eligible;
  final Renewal? renewal;
  final List<RoomType> roomTypes;
  final Application? current;
  final bool surveyDone;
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
      group = j['group'] == null ? null : Group.fromJson(j['group']);

  final int id;
  final String type;
  final String roomTypeName;
  final num? price;
  final String? bedLabel;
  final String status;
  final DateTime holdExpiresAt;
  final String? note;
  final Group? group;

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
      utility = _list(j['utility'], Utility.fromJson);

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
