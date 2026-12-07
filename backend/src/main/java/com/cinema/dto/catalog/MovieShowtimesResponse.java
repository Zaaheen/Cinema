
package com.cinema.dto.catalog;

import java.util.List;

public record MovieShowtimesResponse(
        MovieSummaryResponse movie,
        List<ShowtimeResponse> showtimes
) {
}
