package vn.edu.fpt.campusstay;

import vn.edu.fpt.campusstay.jobs.DailyJob;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A daily job for tests: counts the days it ran, can fail on a day, can hold a tick open. Idle by default. */
public class CountingDailyJob implements DailyJob {

    public final Map<LocalDate, Integer> runs = new ConcurrentHashMap<>();
    private volatile LocalDate failOn;
    private volatile CountDownLatch entered;
    private volatile CountDownLatch release;

    @Override
    public String name() {
        return "TEST_COUNTER";
    }

    @Override
    public List<String> run(LocalDate day) {
        CountDownLatch e = entered;
        if (e != null) {
            entered = null;
            e.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        if (day.equals(failOn)) {
            throw new IllegalStateException("Lỗi thử ở ngày " + day);
        }
        runs.merge(day, 1, Integer::sum);
        return List.of();
    }

    public void failOn(LocalDate day) { failOn = day; }

    /** The next run signals {@code entered}, then waits for {@code release}. */
    public void blockOnce(CountDownLatch entered, CountDownLatch release) {
        this.release = release;
        this.entered = entered;
    }

    public void reset() {
        runs.clear();
        failOn = null;
        entered = null;
    }
}
