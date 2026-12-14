package ec.navispace.bootstrap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.flywaydb.core.Flyway;

public final class MigrateDatabase {
    private MigrateDatabase() {
    }

    public static void main(String[] args) throws IOException {
        String jdbcUrl = Objects.requireNonNull(System.getenv("NAVI_DB_JDBC_URL"), "NAVI_DB_JDBC_URL");
        String passwordFile = Objects.requireNonNull(
                System.getenv("NAVI_DB_MIGRATOR_PASSWORD_FILE"), "NAVI_DB_MIGRATOR_PASSWORD_FILE");
        String password = Files.readString(Path.of(passwordFile)).stripTrailing();
        if (password.isEmpty()) {
            throw new IllegalArgumentException("El archivo de contraseña del migrador está vacío");
        }

        Flyway flyway = Flyway.configure()
                .dataSource(jdbcUrl, "navispace_migrator", password)
                .initSql("SET ROLE navispace_owner")
                .defaultSchema("navispace")
                .locations("classpath:db/migration")
                .createSchemas(false)
                .cleanDisabled(true)
                .validateOnMigrate(true)
                .load();

        flyway.migrate();
        flyway.validate();
    }
}
