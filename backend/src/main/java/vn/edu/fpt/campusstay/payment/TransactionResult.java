package vn.edu.fpt.campusstay.payment;

/** What one incoming transfer did (spec 4.2, 5). */
public enum TransactionResult { MATCHED, UNDERPAID, OVERPAID, LATE, UNMATCHED }
