package vn.edu.fpt.campusstay.roomcheck;

import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.jobs.DailyJob;

import java.time.LocalDate;
import java.util.List;

/** Opens the room checks due today and tells the students about tomorrow's. */
@Component
public class RoomCheckJob implements DailyJob {
    private final CheckScheduleService schedules;

    RoomCheckJob(CheckScheduleService schedules) {
        this.schedules = schedules;
    }

    @Override
    public String name() {
        return "ROOM_CHECK";
    }

    @Override
    public List<String> run(LocalDate day) {
        return schedules.runDay(day);
    }
}
