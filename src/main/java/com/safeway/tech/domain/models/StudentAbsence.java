package com.safeway.tech.domain.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(
        name = "student_absences",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"student_id", "absence_date"},
                name = "uk_student_absences_student_date"
        )
)
@Getter
@Setter
@NoArgsConstructor
public class StudentAbsence extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(optional = false)
    @JoinColumn(name = "transport_id", nullable = false)
    private Transport transport;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reported_by_user_id", nullable = false)
    private User reportedBy;

    @Column(name = "absence_date", nullable = false)
    private LocalDate absenceDate;

    @Column(length = 255)
    private String reason;
}
