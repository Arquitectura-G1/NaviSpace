# Despliegue local

Ejecuta los comandos desde la raíz del repositorio. `node deployment/scripts/init-secrets.mjs` prepara `.env` y tres contraseñas independientes en `.secrets/` y conserva los archivos existentes. En Linux, los directorios se crean con acceso del propietario y los contenedores pueden leer sus archivos montados. En Windows, la carpeta conserva los permisos de la cuenta local. Mantén las credenciales de producción en mecanismos externos autorizados.

## Backend image builds

Compose supplies `docs/api` as the named BuildKit context `api-contract` for both `backend` and `migrate`. The build stage copies the authoritative contract to `/docs/api/openapi.yaml` for Maven verification. Only the application JAR is copied into the runtime image.

For a standalone build, run this command from the repository root with BuildKit enabled.

```sh
docker build --build-context api-contract=./docs/api -f backend/Dockerfile ./backend
```

## Orden y acceso

Compose verifica PostgreSQL por TCP, ejecuta Flyway y espera su salida exitosa. Spring arranca con el usuario runtime y Compose consulta readiness antes de iniciar Caddy. `web` conecta Caddy con Spring, y `data` conecta Spring y el migrador con la base. Caddy reenvía solo el prefijo normativo al puerto de aplicación del backend. Actuator utiliza su propio puerto interno.

Solo `127.0.0.1:8080` se publica con la configuración base. El overlay `compose.dev.yaml` publica además PostgreSQL en `127.0.0.1:5432` y Actuator en `127.0.0.1:8081`. Ambos valores se pueden ajustar en `.env`.

```sh
docker compose --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml config --quiet
docker compose --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml up --build -d
docker compose --env-file .env -f deployment/compose.yaml ps --all
docker compose --env-file .env -f deployment/compose.yaml logs migrate
curl -fsS http://127.0.0.1:8081/actuator/health
curl -fsS http://127.0.0.1:8081/actuator/health/liveness
curl -fsS http://127.0.0.1:8081/actuator/health/readiness
curl -fsS http://127.0.0.1:8080/
curl -i http://127.0.0.1:8080/actuator/health
```

En Windows usa `curl.exe`. Con la base disponible las tres sondas directas deben devolver HTTP 200 y el estado `UP`. La última petición vía Caddy debe devolver HTTP 404.

## Aprovisionamiento y verificación

El proyecto `navispace-im01` crea un volumen propio montado en `/var/lib/postgresql`. La imagen fija `PGDATA=/var/lib/postgresql/18/docker`. El aprovisionamiento se ejecuta al inicializar un volumen nuevo y crea el esquema `navispace` en la base homónima. PostGIS reside en el esquema `public` de la imagen. Cualquier volumen existente se conserva. Un error en la inicialización requiere revisar su estado antes de intentar reprovisionarlo.

| Rol | Uso |
| --- | --- |
| `navispace_admin` | Cuenta de inicialización de la imagen y diagnóstico local |
| `navispace_owner` | Propietario del esquema de aplicación, sin login |
| `navispace_migrator` | Login temporal, asume el rol propietario por conexión de Flyway |
| `navispace_runtime` | Login de Spring, con `CONNECT` y `USAGE`; las futuras migraciones concederán acceso explícito a sus tablas |
| `navispace_backup` | Previsto para la política de respaldo cuando el equipo la implemente |

El diagnóstico de solo lectura imprime las versiones y el directorio de datos y comprueba el historial Flyway y los privilegios de runtime.

```sh
docker compose --env-file .env -f deployment/compose.yaml exec -T db \
  psql -X -v ON_ERROR_STOP=1 -U navispace_admin -d navispace < deployment/database/verify.sql
```

```powershell
Get-Content -Raw deployment/database/verify.sql |
  docker compose --env-file .env -f deployment/compose.yaml exec -T db psql -X -v ON_ERROR_STOP=1 -U navispace_admin -d navispace
```

Para confirmar el digest publicado, usa `docker buildx imagetools inspect postgis/postgis:18-3.7` y contrasta el manifiesto de `linux/amd64` con el digest fijado. [Capas de la imagen PostGIS](https://hub.docker.com/layers/postgis/postgis/18-3.7/images/sha256-f436a4af5c16c778c33f3f50e2ad8bbd34c1399503f749d54bbd16d221b3599c)
