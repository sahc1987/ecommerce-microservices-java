-- One schema + one login per service; each login can only touch its own schema.
-- ponytail: dev-only passwords; prod creates these users from SSM values
DO $$
DECLARE svc text;
BEGIN
  FOREACH svc IN ARRAY ARRAY['user','product','inventory','order','payment','notification'] LOOP
    EXECUTE format('CREATE ROLE %I LOGIN PASSWORD %L', svc || '_svc', svc || '_svc_dev');
    EXECUTE format('CREATE SCHEMA %I AUTHORIZATION %I', svc || '_svc', svc || '_svc');
    EXECUTE format('ALTER ROLE %I SET search_path = %I', svc || '_svc', svc || '_svc');
  END LOOP;
END $$;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
