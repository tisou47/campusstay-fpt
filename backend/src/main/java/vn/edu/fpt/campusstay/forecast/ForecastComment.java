package vn.edu.fpt.campusstay.forecast;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static vn.edu.fpt.campusstay.ai.ClaudeClient.fits;

/** Claude's words on a forecast (đặc tả du-bao-ky-toi 5.3). */
public class ForecastComment {

    /** The field names are the JSON schema Claude must fill in. */
    public record Comment(String tomTat, List<String> dangChuY, List<String> nenChuanBi) {}

    private static final int MAX_SUMMARY = 400;
    private static final int MAX_POINTS = 3;
    private static final int MAX_POINT = 200;
    private static final Pattern NUMBER = Pattern.compile("\\d+([.,]\\d+)*");

    /** Every number must be one that was sent, written the same way: a made-up figure drops the whole comment. */
    static boolean usable(Comment c, String data) {
        return fits(c.tomTat(), MAX_SUMMARY)
                && Stream.of(c.dangChuY(), c.nenChuanBi()).allMatch(points ->
                        points.size() <= MAX_POINTS && points.stream().allMatch(p -> fits(p, MAX_POINT)))
                && numbers(data).containsAll(Stream.of(Stream.of(c.tomTat()), c.dangChuY().stream(), c.nenChuanBi().stream())
                        .flatMap(s -> s).flatMap(s -> numbers(s).stream()).toList());
    }

    private static Set<String> numbers(String s) {
        return NUMBER.matcher(s).results().map(MatchResult::group).collect(Collectors.toCollection(HashSet::new));
    }
}
