package vn.edu.fpt.campusstay.refund;

/** Slice 14 spec 6.1: every reader but the accountant and the student sees only the last 4 digits. */
public final class AccountMask {

    private AccountMask() {}

    public static String mask(String accountNo) {
        return accountNo == null ? null : "••••" + accountNo.substring(Math.max(0, accountNo.length() - 4));
    }
}
