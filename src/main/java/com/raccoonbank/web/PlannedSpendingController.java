package com.raccoonbank.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.raccoonbank.domain.PlannedSpending;
import com.raccoonbank.service.PlannedSpendingService;
import com.raccoonbank.service.PlannedSpendingService.Entry;

@RestController
@RequestMapping("/api/planned-spending")
public class PlannedSpendingController {

    private final PlannedSpendingService service;

    public PlannedSpendingController(PlannedSpendingService service) {
        this.service = service;
    }

    @GetMapping
    public List<PlannedSpendingResponse> findAll() {
        return service.findAll().stream().map(PlannedSpendingController::response).toList();
    }

    @PostMapping
    public ResponseEntity<PlannedSpendingResponse> create(@RequestBody PlannedSpendingRequest request) {
        Entry created = service.create(
                request.dueDate(), request.title(), request.amount(), request.categoryId(),
                request.isSpent());
        return ResponseEntity.status(HttpStatus.CREATED).body(response(created));
    }

    @PutMapping("/{id}")
    public PlannedSpendingResponse update(
            @PathVariable("id") long id,
            @RequestBody PlannedSpendingRequest request) {
        return response(service.update(
                id, request.dueDate(), request.title(), request.amount(), request.categoryId(),
                request.isSpent()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static PlannedSpendingResponse response(Entry entry) {
        PlannedSpending spending = entry.spending();
        return new PlannedSpendingResponse(
                spending.id(), entry.index(), spending.dueDate(), spending.title(),
                spending.amount(), spending.categoryId(), spending.isSpent());
    }

    public record PlannedSpendingRequest(
            LocalDate dueDate,
            String title,
            BigDecimal amount,
            Long categoryId,
            boolean isSpent) {
    }

    public record PlannedSpendingResponse(
            long id,
            int index,
            LocalDate dueDate,
            String title,
            BigDecimal amount,
            Long categoryId,
            boolean isSpent) {
    }
}
