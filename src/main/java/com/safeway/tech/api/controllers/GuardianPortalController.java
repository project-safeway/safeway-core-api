package com.safeway.tech.api.controllers;

import com.safeway.tech.api.dto.guardianportal.GuardianAttendanceItemResponse;
import com.safeway.tech.api.dto.guardianportal.GuardianStudentSummaryResponse;
import com.safeway.tech.api.dto.guardianportal.StudentAbsenceRequest;
import com.safeway.tech.api.dto.guardianportal.StudentAbsenceResponse;
import com.safeway.tech.service.services.GuardianPortalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/guardian-portal")
@RequiredArgsConstructor
public class GuardianPortalController {

    private final GuardianPortalService guardianPortalService;

    @GetMapping("/students")
    public ResponseEntity<List<GuardianStudentSummaryResponse>> listMyStudents() {
        return ResponseEntity.ok(guardianPortalService.listMyStudents());
    }

    @GetMapping("/students/{studentId}/attendances")
    public ResponseEntity<Page<GuardianAttendanceItemResponse>> listStudentAttendances(
            @PathVariable UUID studentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(
                guardianPortalService.listStudentAttendanceHistory(studentId, PageRequest.of(page, size)));
    }

    @GetMapping("/students/{studentId}/absences")
    public ResponseEntity<List<StudentAbsenceResponse>> listStudentAbsences(@PathVariable UUID studentId) {
        return ResponseEntity.ok(guardianPortalService.listStudentAbsences(studentId));
    }

    @PostMapping("/students/{studentId}/absences")
    public ResponseEntity<StudentAbsenceResponse> reportAbsence(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentAbsenceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(guardianPortalService.reportAbsence(studentId, request));
    }

    @DeleteMapping("/students/{studentId}/absences/{absenceId}")
    public ResponseEntity<Void> cancelAbsence(
            @PathVariable UUID studentId,
            @PathVariable UUID absenceId) {
        guardianPortalService.cancelAbsence(studentId, absenceId);
        return ResponseEntity.noContent().build();
    }
}
