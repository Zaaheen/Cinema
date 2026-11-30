package com.cinema.dto.member;

import com.cinema.entity.Member;
import com.cinema.entity.User;
import java.time.LocalDate;

public record MemberProfileResponse(
        Long id, String username, String fullName, String email, String phone,
        String role, String status, String memberCode, LocalDate birthDate,
        String gender, String identityNumber, String address) {

    public static MemberProfileResponse from(User user, Member member) {
        return new MemberProfileResponse(user.getId(), user.getUsername(), user.getFullName(),
                user.getEmail(), user.getPhone(), user.getRole().getCode(), user.getStatus().name(),
                member == null ? null : member.getMemberCode(),
                member == null ? null : member.getBirthDate(),
                member == null ? null : member.getGender(),
                member == null ? null : member.getIdentityNumber(),
                member == null ? null : member.getAddress());
    }
}
