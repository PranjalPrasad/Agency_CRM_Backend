-- V19: leads are no longer converted into clients (the product keeps leads and clients as two separate lists).
-- Removes the column V17 added. Old rows lose only the "converted" marker, nothing else.
ALTER TABLE leads DROP COLUMN converted_client_id;
