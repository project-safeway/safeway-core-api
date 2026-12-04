CREATE TABLE vehicle_reminders (
    id CHAR(36) PRIMARY KEY,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted_at DATETIME NULL,
    transport_id CHAR(36) NOT NULL,
    category VARCHAR(40) NOT NULL,
    title VARCHAR(120) NOT NULL,
    due_date DATE NULL,
    due_mileage INT NULL,
    recurrence_months INT NULL,
    last_completed_at DATE NULL,
    notes VARCHAR(400) NULL,
    CONSTRAINT fk_vehicle_reminders_transport FOREIGN KEY (transport_id) REFERENCES transports (id)
);

CREATE INDEX idx_vehicle_reminders_transport_due_date
    ON vehicle_reminders (transport_id, due_date);
