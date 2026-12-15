-- A lead that was converted into a client. It stays in the table (history) but is hidden from the Leads screen.
ALTER TABLE leads ADD COLUMN converted_client_id BIGINT NULL;