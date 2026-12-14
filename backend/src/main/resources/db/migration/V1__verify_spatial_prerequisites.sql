DO $$
BEGIN
    IF current_setting('server_version_num')::integer <> 180007 THEN
        RAISE EXCEPTION 'Se requiere PostgreSQL 18.7';
    END IF;

    IF (SELECT extversion FROM pg_extension WHERE extname = 'postgis') IS DISTINCT FROM '3.7.0' THEN
        RAISE EXCEPTION 'Se requiere la extensión PostGIS 3.7.0';
    END IF;

    IF public.ST_AsText(public.ST_Point(0, 0)) IS DISTINCT FROM 'POINT(0 0)' THEN
        RAISE EXCEPTION 'La comprobación técnica de PostGIS falló';
    END IF;
END;
$$;
