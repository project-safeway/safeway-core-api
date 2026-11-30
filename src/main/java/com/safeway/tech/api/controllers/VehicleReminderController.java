package com.safeway.tech.api.controllers;

import com.safeway.tech.api.dto.reminder.VehicleReminderRequest;
import com.safeway.tech.api.dto.reminder.VehicleReminderResponse;
import com.safeway.tech.service.services.VehicleReminderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/transports/reminders")
@RequiredArgsConstructor
public class VehicleReminderController {

    private final VehicleReminderService reminderService;

    @GetMapping
    public ResponseEntity<List<VehicleReminderResponse>> list() {
        return ResponseEntity.ok(reminderService.list());
    }

    @PostMapping
    public ResponseEntity<VehicleReminderResponse> create(@RequestBody @Valid VehicleReminderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reminderService.create(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<VehicleReminderResponse> update(
            @PathVariable UUID id, @RequestBody @Valid VehicleReminderRequest request) {
        return ResponseEntity.ok(reminderService.update(id, request));
    }

    @PatchMapping("/{id}/complete")
    public ResponseEntity<VehicleReminderResponse> complete(@PathVariable UUID id) {
        return ResponseEntity.ok(reminderService.complete(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        reminderService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
