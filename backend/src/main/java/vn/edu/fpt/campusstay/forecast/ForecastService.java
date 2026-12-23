package vn.edu.fpt.campusstay.forecast;

import org.springframework.stereotype.Service;

/** Puts history, the upcoming term and its paid applications through {@link Forecaster}. Recomputed each time, never stored. */
@Service
public class ForecastService {

    public ForecastView view() {
        throw new UnsupportedOperationException("Việc 2");
    }
}
