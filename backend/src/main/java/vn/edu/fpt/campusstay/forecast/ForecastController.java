package vn.edu.fpt.campusstay.forecast;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The forecast of the next term, for the manager (spec du-bao-ky-toi 5.5). */
@RestController
@RequestMapping("/api/v1/forecast")
public class ForecastController {

    private final ForecastService forecasts;

    ForecastController(ForecastService forecasts) {
        this.forecasts = forecasts;
    }

    @GetMapping
    @PreAuthorize("hasRole('DORM_MANAGER')")
    ForecastView forecast() {
        return forecasts.view();
    }
}
