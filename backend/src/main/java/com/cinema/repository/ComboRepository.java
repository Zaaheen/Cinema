package com.cinema.repository;

import com.cinema.entity.Combo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComboRepository extends JpaRepository<Combo, Long> {
    List<Combo> findByActiveTrueOrderByIdAsc();
}
