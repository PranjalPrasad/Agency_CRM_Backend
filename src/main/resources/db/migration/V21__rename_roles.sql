UPDATE users SET role = 'AGENCY_ADMIN' WHERE role = 'OWNER';
UPDATE users SET role = 'EXECUTIVE' WHERE role IN ('MANAGER', 'ADS_MANAGER');
UPDATE creative_comments SET author_role = 'AGENCY_ADMIN' WHERE author_role = 'OWNER';
UPDATE creative_comments SET author_role = 'EXECUTIVE' WHERE author_role IN ('MANAGER', 'ADS_MANAGER');
-- audit_logs is left as it is: its rows are part of the hash chain.