package vn.edu.fpt.campusstay;

import vn.edu.fpt.campusstay.common.BusinessClock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Business clock for tests: system time until a test pins it with {@link #set}, plus the demo offset like the real
 * one. Shared by the whole suite.
 */
public class MutableClock extends BusinessClock {

    private volatile Instant fixed;

    public MutableClock() {
        super(Clock.systemUTC());
    }

    public void set(Instant instant) { fixed = instant; }

    /** Back to system time with no offset. */
    public void reset() {
        fixed = null;
        setOffset(Duration.ZERO);
    }

    @Override
    public Instant instant() { return fixed != null ? fixed.plus(offset()) : super.instant(); }
}
