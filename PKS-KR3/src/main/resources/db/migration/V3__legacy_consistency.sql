CREATE UNIQUE INDEX surveys_external_ci ON surveys(lower(external_id));
CREATE FUNCTION survey_consistency() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE n BIGINT;
BEGIN
 IF TG_OP='UPDATE' THEN
  IF OLD.status<>NEW.status AND NOT ((OLD.status='DRAFT' AND NEW.status='ACTIVE') OR (OLD.status='ACTIVE' AND NEW.status='CLOSED')) THEN RAISE EXCEPTION 'Invalid survey status transition' USING ERRCODE='23514'; END IF;
  IF OLD.status<>'DRAFT' AND (OLD.title<>NEW.title OR OLD.description<>NEW.description) THEN RAISE EXCEPTION 'Only drafts can be edited' USING ERRCODE='23514'; END IF;
  IF OLD.status<>NEW.status AND NEW.status='ACTIVE' THEN
   SELECT count(*) INTO n FROM questions WHERE survey_id=NEW.id;
   IF n<1 OR n>5 OR EXISTS(SELECT q.id FROM questions q LEFT JOIN options o ON o.question_id=q.id WHERE q.survey_id=NEW.id GROUP BY q.id HAVING count(o.id)<2 OR count(o.id)>10) THEN RAISE EXCEPTION 'Survey needs 1-5 questions with 2-10 options' USING ERRCODE='23514'; END IF;
  END IF;
  IF NEW.version=OLD.version THEN NEW.version=OLD.version+1; END IF;
 END IF;
 NEW.updated_at=now();
 NEW.readiness_level=CASE WHEN NEW.status='CLOSED' THEN 'NOT_APPLICABLE' WHEN NEW.status='DRAFT' THEN 'LOW' WHEN NEW.response_target IS NULL OR NEW.response_target=0 THEN 'MEDIUM' ELSE 'HIGH' END;
 RETURN NEW;
END $$;
CREATE TRIGGER survey_consistency_trg BEFORE INSERT OR UPDATE ON surveys FOR EACH ROW EXECUTE FUNCTION survey_consistency();
UPDATE surveys SET readiness_level=CASE WHEN status='CLOSED' THEN 'NOT_APPLICABLE' WHEN status='DRAFT' THEN 'LOW' ELSE 'MEDIUM' END;
