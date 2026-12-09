-- AB_POSITIVE / AB_NEGATIVE are 11 characters and did not fit into VARCHAR(10)
ALTER TABLE patients ALTER COLUMN blood_type TYPE VARCHAR(20);
