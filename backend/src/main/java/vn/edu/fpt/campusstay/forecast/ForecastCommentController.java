package vn.edu.fpt.campusstay.forecast;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.forecast.ForecastComment.Comment;

/** Claude's comment on the forecast as it stands now. */
@RestController
@RequestMapping("/api/v1/forecast/comment")
public class ForecastCommentController {

    /** {@code comment}: null when the AI gave none. */
    record CommentView(Comment comment) {}

    private final ForecastService forecasts;
    private final ForecastComment comments;

    ForecastCommentController(ForecastService forecasts, ForecastComment comments) {
        this.forecasts = forecasts;
        this.comments = comments;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    CommentView write() {
        return new CommentView(comments.write(forecasts.view()).orElse(null));
    }
}
