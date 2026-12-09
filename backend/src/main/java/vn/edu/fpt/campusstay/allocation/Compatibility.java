package vn.edu.fpt.campusstay.allocation;

import vn.edu.fpt.campusstay.allocation.Allocator.Person;

import java.util.Map;

/**
 * Compatibility S(u,v) in 0–100 (design §9.1): weighted lifestyle distance over the active questions both students
 * answered (50 when there is none), plus same cohort and same major, mixed by the MATCH_WEIGHT_* settings.
 */
public final class Compatibility {

    private Compatibility() {}

    /** W in percent (0–100); {@code questions}: active question code → weight 1–5. */
    public record Weights(double lifestyle, double cohort, double major, Map<String, Integer> questions) {}

    /** Score of a student with {@code otherStudentId}, split into its parts. */
    public record Pair(long otherStudentId, double total, double lifestyle, boolean sameCohort, boolean sameMajor) {}

    public static Pair score(Person a, Person b, Weights w) {
        double sum = 0;
        double max = 0;
        if (a.answers() != null && b.answers() != null) {
            for (Map.Entry<String, Integer> q : w.questions().entrySet()) {
                Integer u = a.answers().get(q.getKey());
                Integer v = b.answers().get(q.getKey());
                if (u != null && v != null) {
                    sum += q.getValue() * (double) (u - v) * (u - v);
                    max += q.getValue() * 16.0;
                }
            }
        }
        return pair(b.studentId(), lifestyle(sum, max), a.cohort(), b.cohort(), a.major(), b.major(), w);
    }

    /** Fast path for the allocator: answers as arrays in one question order, 0 = not answered. */
    static double total(int[] u, int[] v, int[] weights, String cohortU, String cohortV, String majorU, String majorV, Weights w) {
        double sum = 0;
        double max = 0;
        if (u != null && v != null) {
            for (int i = 0; i < weights.length; i++) {
                if (u[i] != 0 && v[i] != 0) {
                    double d = u[i] - v[i];
                    sum += weights[i] * d * d;
                    max += weights[i] * 16.0;
                }
            }
        }
        return pair(0, lifestyle(sum, max), cohortU, cohortV, majorU, majorV, w).total();
    }

    private static double lifestyle(double sum, double max) {
        return max == 0 ? 50 : 100 * (1 - Math.sqrt(sum) / Math.sqrt(max));
    }

    private static Pair pair(long other, double lifestyle, String cohortU, String cohortV, String majorU, String majorV, Weights w) {
        boolean sameCohort = cohortU != null && cohortU.equals(cohortV); // unknown never counts as "same"
        boolean sameMajor = majorU != null && majorU.equals(majorV);
        double total = w.lifestyle() / 100 * lifestyle + (sameCohort ? w.cohort() : 0) + (sameMajor ? w.major() : 0);
        return new Pair(other, total, lifestyle, sameCohort, sameMajor);
    }
}
