package vn.edu.fpt.campusstay;

import vn.edu.fpt.campusstay.common.ClockConfig;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** Business clock for tests: system time until a test pins it with {@link #set}. Shared by the whole suite. */
public class MutableClock extends Clock {

    private volatile Instant fixed;

    public void set(Instant instant) { fixed = instant; }

    public void reset() { fixed = null; }

    @Override
    public Instant instant() { return fixed != null ? fixed : Instant.now(); }

    @Override
    public ZoneId getZone() { return ClockConfig.ZONE; }

    @Override
    public Clock withZone(ZoneId zone) { return this; }
}
