CREATE TABLE app_user (
                          id UUID PRIMARY KEY,
                          email VARCHAR(254) NOT NULL UNIQUE,
                          display_name VARCHAR(160) NOT NULL,
 legacy_id BIGINT UNIQUE REFERENCES users(id),
                          password_hash VARCHAR(100) NOT NULL,
                          enabled BOOLEAN NOT NULL DEFAULT TRUE,
                          password_change_required BOOLEAN NOT NULL DEFAULT TRUE,
                          failed_login_attempts INTEGER NOT NULL DEFAULT 0,
                          locked_until TIMESTAMPTZ,
                          created_at TIMESTAMPTZ NOT NULL,
                          updated_at TIMESTAMPTZ NOT NULL,
                          version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE app_user_role (
                               user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
                               role VARCHAR(32) NOT NULL,
                               PRIMARY KEY (user_id, role)
);

CREATE TABLE refresh_session (
                                 id UUID PRIMARY KEY,
                                 user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
                                 token_hash VARCHAR(64) NOT NULL UNIQUE,
                                 expires_at TIMESTAMPTZ NOT NULL,
                                 revoked_at TIMESTAMPTZ,
                                 replaced_by UUID,
                                 user_agent VARCHAR(500),
                                 ip_address VARCHAR(64),
                                 created_at TIMESTAMPTZ NOT NULL,
                                 last_used_at TIMESTAMPTZ
);

CREATE INDEX idx_refresh_user
    ON refresh_session(user_id);

CREATE INDEX idx_refresh_expires
    ON refresh_session(expires_at);


CREATE TABLE survey_category (
                             id UUID PRIMARY KEY,
                             code VARCHAR(50) NOT NULL UNIQUE,
                             name VARCHAR(200),
                             campaign_year INTEGER,
                             active BOOLEAN NOT NULL DEFAULT TRUE,
                             created_at TIMESTAMPTZ NOT NULL,
                             updated_at TIMESTAMPTZ NOT NULL,
                             version BIGINT NOT NULL DEFAULT 0
);


ALTER TABLE surveys ADD COLUMN uuid UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE;
ALTER TABLE surveys ADD COLUMN external_id VARCHAR(100) UNIQUE;
ALTER TABLE surveys ADD COLUMN category_id UUID REFERENCES survey_category(id);
ALTER TABLE surveys ADD COLUMN response_target NUMERIC(5,2) CHECK(response_target BETWEEN 0 AND 100);
ALTER TABLE surveys ADD COLUMN anonymous BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE surveys ADD COLUMN readiness_level VARCHAR(32) NOT NULL DEFAULT 'LOW';
ALTER TABLE surveys ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE surveys ADD COLUMN archived_at TIMESTAMPTZ;
ALTER TABLE surveys ADD COLUMN archived_by UUID REFERENCES app_user(id);
ALTER TABLE surveys ADD COLUMN created_by UUID REFERENCES app_user(id);
ALTER TABLE surveys ADD COLUMN updated_by UUID REFERENCES app_user(id);
ALTER TABLE surveys ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE surveys ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE surveys ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'Europe/Moscow';
UPDATE surveys SET external_id='KR1-'||id;
CREATE INDEX survey_search_idx ON surveys(title,external_id);
CREATE INDEX survey_category_idx ON surveys(category_id);
CREATE INDEX survey_status_idx ON surveys(status,archived,readiness_level);
CREATE TABLE survey_tag (
                             survey_id UUID NOT NULL REFERENCES surveys(uuid) ON DELETE CASCADE,
                             tag VARCHAR(50) NOT NULL,
                             PRIMARY KEY (survey_id, tag)
);

CREATE INDEX idx_survey_tag_value
    ON survey_tag(tag);


CREATE TABLE survey_note (
                              id UUID PRIMARY KEY,
                              survey_id UUID NOT NULL REFERENCES surveys(uuid) ON DELETE CASCADE,
                              author_id UUID NOT NULL REFERENCES app_user(id),
                              body VARCHAR(4000) NOT NULL,
                              pinned BOOLEAN NOT NULL DEFAULT FALSE,
                              created_at TIMESTAMPTZ NOT NULL,
                              updated_at TIMESTAMPTZ NOT NULL,
                              version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_note_survey
    ON survey_note(survey_id, pinned DESC, created_at DESC);


CREATE TABLE audit_event (
                             id UUID PRIMARY KEY,
                             actor_id UUID,
                             actor_email VARCHAR(254),
                             event_type VARCHAR(80) NOT NULL,
                             entity_type VARCHAR(80),
                             entity_id UUID,
                             summary VARCHAR(1000) NOT NULL,
                             correlation_id VARCHAR(100),
                             ip_address VARCHAR(64),
                             user_agent VARCHAR(500),
                             occurred_at TIMESTAMPTZ NOT NULL,
                             details_json TEXT
);

CREATE INDEX idx_audit_occurred
    ON audit_event(occurred_at DESC);

CREATE INDEX idx_audit_actor
    ON audit_event(actor_email);

CREATE INDEX idx_audit_entity
    ON audit_event(entity_type, entity_id);

CREATE FUNCTION survey_account_person() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 INSERT INTO users(name,email) VALUES(NEW.display_name,lower(NEW.email))
 ON CONFLICT(email) DO UPDATE SET name=EXCLUDED.name RETURNING id INTO NEW.legacy_id;
 RETURN NEW;
END $$;
CREATE TRIGGER survey_account_person_trg BEFORE INSERT ON app_user FOR EACH ROW EXECUTE FUNCTION survey_account_person();
INSERT INTO survey_category(id,code,name,active,created_at,updated_at,version) VALUES(gen_random_uuid(),'GENERAL','Общие опросы',true,now(),now(),0);
UPDATE surveys SET category_id=(SELECT id FROM survey_category WHERE code='GENERAL');
