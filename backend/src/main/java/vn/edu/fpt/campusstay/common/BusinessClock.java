package vn.edu.fpt.campusstay.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Business time: real time plus an offset read at each call. The offset stays zero outside the demo profile; in
 * demo, time travel moves it forward (spec slice 5 §3). Login, OTP and rate limits do not use this clock.
 */
public class BusinessClock extends Clock {

    private final Clock base;
    private volatile Duration offset = Duration.ZERO;

    public BusinessClock(Clock base) {
        this.base = base;
    }

    public Duration offset() {
        return offset;
    }

    public void setOffset(Duration offset) {
        this.offset = offset;
    }

    @Override
    public Instant instant() {
        return base.instant().plus(offset);
    }

    @Override
    public ZoneId getZone() {
        return ClockConfig.ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
