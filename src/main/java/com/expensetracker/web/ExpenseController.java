package com.expensetracker.web;

import com.expensetracker.dto.BudgetRequest;
import com.expensetracker.dto.DashboardSummary;
import com.expensetracker.dto.ExpenseRequest;
import com.expensetracker.model.Budget;
import com.expensetracker.model.Category;
import com.expensetracker.model.Expense;
import com.expensetracker.model.User;
import com.expensetracker.service.AuthService;
import com.expensetracker.service.BudgetService;
import com.expensetracker.service.DashboardService;
import com.expensetracker.service.ExpenseService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ExpenseController {

    private final ExpenseService expenseService;
    private final BudgetService budgetService;
    private final DashboardService dashboardService;
    private final AuthService authService;

    public ExpenseController(ExpenseService expenseService, BudgetService budgetService,
                             DashboardService dashboardService, AuthService authService) {
        this.expenseService = expenseService;
        this.budgetService = budgetService;
        this.dashboardService = dashboardService;
        this.authService = authService;
    }

    @GetMapping("/categories")
    public Category[] categories() { return Category.values(); }

    @GetMapping("/expenses")
    public List<Expense> expenses(Authentication auth) {
        return expenseService.recent(authService.requireCurrentUser(auth));
    }

    @PostMapping("/expenses")
    public Expense addExpense(Authentication auth, @RequestBody ExpenseRequest req) {
        return expenseService.add(authService.requireCurrentUser(auth), req);
    }

    @DeleteMapping("/expenses/{id}")
    public Map<String, Object> deleteExpense(Authentication auth, @PathVariable Long id) {
        User user = authService.requireCurrentUser(auth);
        expenseService.delete(user, id);
        return Map.of("deleted", true, "id", id);
    }

    @GetMapping("/dashboard")
    public DashboardSummary dashboard(Authentication auth) {
        return dashboardService.summary(authService.requireCurrentUser(auth));
    }

    @GetMapping("/budgets")
    public List<Budget> budgets(Authentication auth) {
        return budgetService.all(authService.requireCurrentUser(auth));
    }

    @PostMapping("/budgets")
    public Budget setBudget(Authentication auth, @RequestBody BudgetRequest req) {
        return budgetService.set(authService.requireCurrentUser(auth), req);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
