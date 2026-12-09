package vn.edu.fpt.campusstay.student;

import vn.edu.fpt.campusstay.common.Gender;

/** What the academic system (FAP later, the imported list today) knows about a student. */
public record StudentProfile(String studentCode, String fullName, String email, Gender gender, String cohort,
                             String major, AcademicStatus academicStatus) {}
