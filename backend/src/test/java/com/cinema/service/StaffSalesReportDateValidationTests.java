package com.cinema.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.controller.staff.StaffSaleHistoryController;
import com.cinema.controller.staff.StaffSalesReportController;
import com.cinema.exception.BusinessException;
import com.cinema.exception.GlobalExceptionHandler;
import com.cinema.service.staff.StaffSaleHistoryService;
import com.cinema.service.staff.StaffSalesReportService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * The report services validate the date range before touching repositories, so
 * these tests do not need a database. Reversed and equal ranges must map to the
 * documented 400 response instead of falling through to the 500 handler.
 */
class StaffSalesReportDateValidationTests {

    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-02T00:00:00Z");
    private static final Authentication EMPLOYEE =
            UsernamePasswordAuthenticationToken.authenticated("employee", "n/a", List.of());

    @Test
    void equalAndReversedRangesAreBadRequests() {
        StaffSalesReportService summary = new StaffSalesReportService(null, null);
        StaffSaleHistoryService history = new StaffSaleHistoryService(null, null, null);

        assertBadRequest(() -> summary.getMySalesSummary("employee", FROM, FROM));
        assertBadRequest(() -> summary.getMySalesSummary("employee", TO, FROM));
        assertBadRequest(() -> history.getMySaleHistory("employee", FROM, FROM));
        assertBadRequest(() -> history.getMySaleHistory("employee", TO, FROM));
    }

    @Test
    void invalidRangeReachesTheHttpLayerAsBadRequest() throws Exception {
        MockMvc mvc = MockMvcBuilders
                .standaloneSetup(
                        new StaffSalesReportController(new StaffSalesReportService(null, null)),
                        new StaffSaleHistoryController(new StaffSaleHistoryService(null, null, null)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        for (String path : List.of("/api/v1/staff/sales-reports/summary",
                "/api/v1/staff/sales-reports/history")) {
            assertBadRequestAt(mvc, path, "2026-01-02T00:00:00Z", "2026-01-01T00:00:00Z");
            assertBadRequestAt(mvc, path, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        }
    }

    private void assertBadRequestAt(MockMvc mvc, String path, String from, String to)
            throws Exception {
        mvc.perform(get(path)
                        .principal(EMPLOYEE)
                        .param("fromDate", from)
                        .param("toDate", to))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("INVALID_REPORT_DATE_RANGE"));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable call) {
        BusinessException error = assertThrows(BusinessException.class, call);
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("INVALID_REPORT_DATE_RANGE", error.getMessage());
    }
}
