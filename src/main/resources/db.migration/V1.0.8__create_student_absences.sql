CREATE TABLE student_absences (
    id CHAR(36) PRIMARY KEY,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted_at DATETIME NULL,
    student_id CHAR(36) NOT NULL,
    transport_id CHAR(36) NOT NULL,
    reported_by_user_id CHAR(36) NOT NULL,
    absence_date DATE NOT NULL,
    reason VARCHAR(255) NULL,
    CONSTRAINT uk_student_absences_student_date UNIQUE (student_id, absence_date),
    CONSTRAINT fk_student_absences_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_absences_transport FOREIGN KEY (transport_id) REFERENCES transports (id),
    CONSTRAINT fk_student_absences_user FOREIGN KEY (reported_by_user_id) REFERENCES users (id)
);

CREATE INDEX idx_student_absences_transport_date
    ON student_absences (transport_id, absence_date);
