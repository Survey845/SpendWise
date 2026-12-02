package com.expensetracker.repository;

import com.expensetracker.dto.CategoryTotal;
import com.expensetracker.model.Expense;
import com.expensetracker.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    List<Expense> findTop100ByUserOrderBySpentOnDescIdDesc(User user);

    long countByUserAndSpentOnBetween(User user, LocalDate start, LocalDate end);

    boolean existsByIdAndUser(Long id, User user);

    void deleteByIdAndUser(Long id, User user);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e WHERE e.user = :user AND e.spentOn BETWEEN :start AND :end")
    BigDecimal sumBetween(@Param("user") User user, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e WHERE e.user = :user")
    BigDecimal sumAll(@Param("user") User user);

    @Query("SELECT e.category AS category, SUM(e.amount) AS total " +
           "FROM Expense e WHERE e.user = :user AND e.spentOn BETWEEN :start AND :end GROUP BY e.category")
    List<CategoryTotal> totalsByCategoryBetween(@Param("user") User user, @Param("start") LocalDate start, @Param("end") LocalDate end);
}
