package com.expensetracker.config;

import com.expensetracker.model.Budget;
import com.expensetracker.model.Category;
import com.expensetracker.model.Expense;
import com.expensetracker.model.User;
import com.expensetracker.repository.BudgetRepository;
import com.expensetracker.repository.ExpenseRepository;
import com.expensetracker.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Seeds a sample user, expenses, and budgets only when running with the "dev" profile. */
@Component
@Profile("dev")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepo;
    private final ExpenseRepository expenseRepo;
    private final BudgetRepository budgetRepo;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepo, ExpenseRepository expenseRepo,
                           BudgetRepository budgetRepo, PasswordEncoder passwordEncoder) {
        this.userRepo = userRepo;
        this.expenseRepo = expenseRepo;
        this.budgetRepo = budgetRepo;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (userRepo.count() > 0) return;

        User demo = new User("demo@spendwise.app", passwordEncoder.encode("spendwise"));
        demo.setVerified(true);
        demo = userRepo.save(demo);

        LocalDate today = LocalDate.now();
        LocalDate first = today.withDayOfMonth(1);

        add(demo, "Groceries at supermarket", "1850.00", Category.FOOD, today, first);
        add(demo, "Coffee", "250.00", Category.FOOD, today, first);
        add(demo, "Lunch with friends", "850.00", Category.FOOD, today.minusDays(3), first);
        add(demo, "Auto rickshaw", "120.00", Category.TRANSPORT, today.minusDays(1), first);
        add(demo, "Metro card recharge", "500.00", Category.TRANSPORT, today.minusDays(5), first);
        add(demo, "Movie tickets", "600.00", Category.ENTERTAINMENT, today.minusDays(2), first);
        add(demo, "Music subscription", "199.00", Category.ENTERTAINMENT, today.minusDays(6), first);
        add(demo, "Electricity bill", "2400.00", Category.BILLS, today.minusDays(3), first);
        add(demo, "Internet bill", "799.00", Category.BILLS, today.minusDays(8), first);
        add(demo, "New headphones", "3200.00", Category.SHOPPING, today.minusDays(4), first);
        add(demo, "T-shirt", "999.00", Category.SHOPPING, today.minusDays(9), first);
        add(demo, "Pharmacy", "430.00", Category.HEALTH, today.minusDays(7), first);

        budget(demo, Category.FOOD, "6000");
        budget(demo, Category.TRANSPORT, "2000");
        budget(demo, Category.SHOPPING, "4000");
        budget(demo, Category.BILLS, "4000");
        budget(demo, Category.ENTERTAINMENT, "2000");
        budget(demo, Category.HEALTH, "3000");
    }

    private void add(User user, String desc, String amount, Category cat, LocalDate date, LocalDate floor) {
        if (date.isBefore(floor)) date = floor;
        expenseRepo.save(new Expense(user, desc, new BigDecimal(amount), cat, date));
    }

    private void budget(User user, Category cat, String limit) {
        budgetRepo.save(new Budget(user, cat, new BigDecimal(limit)));
    }
}
