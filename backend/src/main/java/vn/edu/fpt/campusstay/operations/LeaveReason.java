package vn.edu.fpt.campusstay.operations;

import vn.edu.fpt.campusstay.settings.SettingKey;

/** Lát 23, BR-HOAN-03..05: why a student leaves before the term ends; each reason has its own refund percent. */
public enum LeaveReason {
    VOLUNTARY(SettingKey.REFUND_PERCENT_VOLUNTARY),
    DISCIPLINE(SettingKey.REFUND_PERCENT_DISCIPLINE),
    SCHOOL(SettingKey.REFUND_PERCENT_SCHOOL);

    private final SettingKey percentKey;

    LeaveReason(SettingKey percentKey) {
        this.percentKey = percentKey;
    }

    public SettingKey percentKey() {
        return percentKey;
    }
}
