ALTER TABLE app_user ADD COLUMN credential_version UUID NOT NULL DEFAULT gen_random_uuid();
