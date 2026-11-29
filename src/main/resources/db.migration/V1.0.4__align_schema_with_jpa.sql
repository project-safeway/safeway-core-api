-- Alinha schema SQL com as entidades JPA (Address, Student)
UPDATE addresses
SET type = 'RESIDENTIAL'
WHERE type IS NULL;

UPDATE addresses
SET principal = FALSE
WHERE principal IS NULL;

ALTER TABLE addresses
    MODIFY COLUMN number VARCHAR(10) NOT NULL;

ALTER TABLE addresses
    MODIFY COLUMN type VARCHAR(50) NOT NULL;

ALTER TABLE addresses
    MODIFY COLUMN principal BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE students
SET monthly_fee = 0.00
WHERE monthly_fee IS NULL;

UPDATE students
SET due_date = 1
WHERE due_date IS NULL;

ALTER TABLE students
    MODIFY COLUMN monthly_fee DECIMAL(10, 2) NOT NULL;

ALTER TABLE students
    MODIFY COLUMN due_date TINYINT NOT NULL;
