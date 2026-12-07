
package com.cinema.service;

import com.cinema.dto.member.StaffMemberLookupResponse;
import com.cinema.entity.Member;
import com.cinema.exception.BusinessException;
import com.cinema.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class StaffMemberLookupService {

    private final MemberRepository memberRepository;
    private final PointLedgerService pointLedgerService;

    public StaffMemberLookupService(
            MemberRepository memberRepository,
            PointLedgerService pointLedgerService
    ) {
        this.memberRepository = memberRepository;
        this.pointLedgerService = pointLedgerService;
    }

    public StaffMemberLookupResponse lookup(String keyword) {

        if (!StringUtils.hasText(keyword)) {
            throw BusinessException.badRequest("CUSTOMER_CONTACT_REQUIRED");
        }

        String value = keyword.trim();

        Member member = memberRepository.findByUserPhone(value)
                .or(() -> memberRepository.findByUserEmail(value))
                .or(() -> memberRepository.findByMemberCode(value.toUpperCase()))
                .orElseThrow(() ->
                        BusinessException.notFound("CUSTOMER_MEMBER_NOT_FOUND")
                );

        long debtPoints = pointLedgerService.debt(member.getId());

        long availablePoints = debtPoints > 0
                ? 0
                : pointLedgerService.spendableBalance(member.getId());

        return new StaffMemberLookupResponse(
                member.getId(),
                member.getMemberCode(),
                member.getUser().getFullName(),
                member.getUser().getPhone(),
                member.getUser().getEmail(),
                availablePoints,
                pointLedgerService.pendingRefundPoints(member.getId()),
                debtPoints
        );
    }
}
