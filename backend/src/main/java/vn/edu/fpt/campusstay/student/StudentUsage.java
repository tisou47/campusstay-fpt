package vn.edu.fpt.campusstay.student;

import org.springframework.stereotype.Component;

/**
 * The single place that decides whether a student is referenced by business records, which blocks deleting them.
 * Nothing references students yet; slice 3 adds "has an application" here.
 */
@Component
public class StudentUsage {

    public boolean isReferenced(long studentId) {
        return false;
    }
}
