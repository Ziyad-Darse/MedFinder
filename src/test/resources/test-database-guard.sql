\set ON_ERROR_STOP on

SELECT system_identifier::text = :'expected_system_identifier' AS expected_cluster
FROM pg_control_system()
\gset

\if :expected_cluster
\else
\echo 'PostgreSQL cluster identity did not match the local system identifier.'
\quit 3
\endif

DO $$
BEGIN
    IF current_database() <> 'medfinder_test' THEN
        RAISE EXCEPTION 'This guard script may only be applied to medfinder_test.';
    END IF;
END
$$;

CREATE TABLE IF NOT EXISTS public.medfinder_test_guard (
    guard_id SMALLINT PRIMARY KEY CHECK (guard_id = 1),
    guard_token TEXT NOT NULL CHECK (length(guard_token) >= 32)
);

INSERT INTO public.medfinder_test_guard (guard_id, guard_token)
VALUES (1, :'guard_token')
ON CONFLICT (guard_id) DO UPDATE
SET guard_token = EXCLUDED.guard_token;

CREATE OR REPLACE FUNCTION public.medfinder_test_system_identifier()
RETURNS TEXT
LANGUAGE SQL
SECURITY DEFINER
SET search_path = pg_catalog
AS $function$
    SELECT system_identifier::text FROM pg_control_system()
$function$;

REVOKE ALL ON FUNCTION public.medfinder_test_system_identifier() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.medfinder_test_system_identifier() TO medfinder_test;
GRANT SELECT ON TABLE public.medfinder_test_guard TO medfinder_test;
