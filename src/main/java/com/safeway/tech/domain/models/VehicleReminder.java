package com.safeway.tech.domain.models;

import com.safeway.tech.domain.enums.VehicleReminderCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "vehicle_reminders")
@Getter
@Setter
@NoArgsConstructor
public class VehicleReminder extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "transport_id", nullable = false)
    private Transport transport;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private VehicleReminderCategory category;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "due_mileage")
    private Integer dueMileage;

    @Column(name = "recurrence_months")
    private Integer recurrenceMonths;

    @Column(name = "last_completed_at")
    private LocalDate lastCompletedAt;

    @Column(length = 400)
    private String notes;
}
