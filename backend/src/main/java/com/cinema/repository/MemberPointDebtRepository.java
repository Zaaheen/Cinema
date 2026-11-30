package com.cinema.repository;

import com.cinema.entity.MemberPointDebt;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberPointDebtRepository extends JpaRepository<MemberPointDebt, Long> {
    List<MemberPointDebt> findByMemberIdAndRemainingPointsGreaterThanOrderByIdAsc(Long memberId, int zero);
}
