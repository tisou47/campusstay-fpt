package vn.edu.fpt.campusstay.settings;

/** Only DECIMAL accepts fractions; MONEY, INTEGER and PERCENT are whole numbers; TEXT is a string (a regex today). */
public enum SettingType { MONEY, DECIMAL, INTEGER, PERCENT, TEXT }
