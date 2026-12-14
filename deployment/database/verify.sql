SELECT version();
SELECT public.PostGIS_Full_Version();
SHOW data_directory;

DO $$
BEGIN
    IF current_setting('server_version_num')::integer <> 180007
       OR (SELECT extversion FROM pg_extension WHERE extname = 'postgis') IS DISTINCT FROM '3.7.0' THEN
        RAISE EXCEPTION 'Versiones de PostgreSQL/PostGIS distintas del objetivo';
    END IF;

    IF current_setting('data_directory') <> '/var/lib/postgresql/18/docker' THEN
        RAISE EXCEPTION 'Ruta de datos inesperada en la imagen PostgreSQL 18';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM navispace.flyway_schema_history WHERE version = '1' AND success
    ) THEN
        RAISE EXCEPTION 'Falta el registro exitoso de la migración V1';
    END IF;

    IF has_schema_privilege('navispace_runtime', 'navispace', 'CREATE')
       OR has_table_privilege('navispace_runtime', 'navispace.flyway_schema_history', 'SELECT')
       OR pg_has_role('navispace_runtime', 'navispace_owner', 'MEMBER') THEN
        RAISE EXCEPTION 'Privilegios excesivos del usuario runtime';
    END IF;
END;
$$;
