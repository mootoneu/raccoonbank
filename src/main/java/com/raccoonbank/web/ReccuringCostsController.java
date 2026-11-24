package com.raccoonbank.web;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.raccoonbank.domain.ReccuringCosts;
import com.raccoonbank.service.ReccuringCostsService;

@RestController
@RequestMapping("/api/reccuring-costs")
public class ReccuringCostsController {

    private final ReccuringCostsService service;

    public ReccuringCostsController(ReccuringCostsService service) {
        this.service = service;
    }

    @GetMapping
    public List<ReccuringCosts> findAll() {
        return service.findAll();
    }

    @PostMapping
    public ResponseEntity<ReccuringCosts> create(@RequestBody ReccuringCostsRequest request) {
        ReccuringCosts created = service.create(
                request.day(), request.title(), request.amount(), request.categoryId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public ReccuringCosts update(
            @PathVariable("id") long id,
            @RequestBody ReccuringCostsRequest request) {
        return service.update(
                id, request.day(), request.title(), request.amount(), request.categoryId());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    public record ReccuringCostsRequest(
            int day,
            String title,
            BigDecimal amount,
            Long categoryId) {
    }
}
