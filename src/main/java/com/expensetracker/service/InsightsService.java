package com.expensetracker.service;

import com.expensetracker.repository.ExpenseRepository;
import com.expensetracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically logs an application-level heartbeat on a background timer.
 */
@Component
public class InsightsService {
    private static final Logger log = LoggerFactory.getLogger(InsightsService.class);

    private final UserRepository userRepo;
    private final ExpenseRepository expenseRepo;

    public InsightsService(UserRepository userRepo, ExpenseRepository expenseRepo) {
        this.userRepo = userRepo;
        this.expenseRepo = expenseRepo;
    }

    @Scheduled(initialDelay = 60000, fixedRate = 60000)
    public void logInsight() {
        try {
            log.info("[insight] {} registered users, {} total expenses",
                    userRepo.count(), expenseRepo.count());
        } catch (Exception e) {
            log.warn("Insight task failed: {}", e.getMessage());
        }
    }
}
