package vn.edu.fpt.campusstay.common;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.text.BreakIterator;
import java.util.Locale;

/** Lát 26 dòng 75: counts what a person sees as characters, not UTF-16 units; null is valid. */
public class MaxCharsValidator implements ConstraintValidator<MaxChars, String> {

    private int max;

    @Override
    public void initialize(MaxChars a) {
        max = a.value();
    }

    @Override
    public boolean isValid(String s, ConstraintValidatorContext context) {
        return s == null || count(s) <= max;
    }

    // Grapheme clusters (JDK 20+), as Flutter's maxLength counts: a ZWJ family or a flag is one.
    static int count(String s) {
        BreakIterator it = BreakIterator.getCharacterInstance(Locale.ROOT);
        it.setText(s);
        int n = 0;
        while (it.next() != BreakIterator.DONE) {
            n++;
        }
        return n;
    }
}
