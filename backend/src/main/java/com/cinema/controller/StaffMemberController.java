
package com.cinema.controller;

import com.cinema.common.ApiResponse;
import com.cinema.dto.member.StaffMemberLookupResponse;
import com.cinema.service.StaffMemberLookupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/members")
@Tag(name = "Staff Members", description = "Tra cứu hội viên dành cho nhân viên")
public class StaffMemberController {

    private final StaffMemberLookupService staffMemberLookupService;

    public StaffMemberController(
            StaffMemberLookupService staffMemberLookupService
    ) {
        this.staffMemberLookupService = staffMemberLookupService;
    }

    @GetMapping("/lookup")
    @Operation(summary = "Tra cứu hội viên bằng số điện thoại, email hoặc mã hội viên")
    public ApiResponse<StaffMemberLookupResponse> lookup(
            @RequestParam String keyword
    ) {
        return ApiResponse.ok(
                staffMemberLookupService.lookup(keyword)
        );
    }
}
