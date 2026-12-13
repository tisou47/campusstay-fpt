package vn.edu.fpt.campusstay.student;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The single place that decides whether a student is referenced by business records, which blocks deleting them. */
@Component
public class StudentUsage {

    private final JdbcClient jdbc;

    public StudentUsage(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Has an application, a booking or a credit violation (cancelled ones too: discipline history), in any status. */
    public boolean isReferenced(long studentId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM room_applications WHERE student_id = :id)
                            OR EXISTS (SELECT 1 FROM bookings WHERE student_id = :id)
                            OR EXISTS (SELECT 1 FROM credit_violations WHERE student_id = :id)""")
                .param("id", studentId).query(Boolean.class).single();
    }
}
