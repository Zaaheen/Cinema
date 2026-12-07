
package com.cinema.dto.member;

public record StaffMemberLookupResponse(
        Long id,
        String memberCode,
        String fullName,
        String phone,
        String email,
        long availablePoints,
        long pendingRefundPoints,
        long debtPoints
) {
}
