package ec.navispace.bootstrap;

import ec.navispace.modules.spatial.application.PilotImport;
import ec.navispace.modules.spatial.infrastructure.PilotGeoJson;
import ec.navispace.modules.spatial.infrastructure.PostgisPilotWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

public final class LoadPilotCartography {
    private LoadPilotCartography() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 2 || !"--development".equals(args[0])) {
            throw new IllegalArgumentException("Uso: LoadPilotCartography --development <directorio-del-piloto>");
        }
        String url = Objects.requireNonNull(System.getenv("NAVI_DB_JDBC_URL"), "NAVI_DB_JDBC_URL");
        if (!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):[0-9]+/navispace")) {
            throw new IllegalArgumentException("La carga de desarrollo requiere una conexión local explícita a navispace.");
        }
        Path passwordFile = Path.of(Objects.requireNonNull(System.getenv("NAVI_DB_MIGRATOR_PASSWORD_FILE"),
                "NAVI_DB_MIGRATOR_PASSWORD_FILE"));
        String password = Files.readString(passwordFile).stripTrailing();
        if (password.isEmpty()) {
            throw new IllegalArgumentException("El archivo de contraseña del migrador está vacío.");
        }

        var dataSource = new DriverManagerDataSource(url, "navispace_migrator", password);
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        var importer = new PilotImport(new PostgisPilotWriter(JdbcClient.create(dataSource), transaction));
        PilotImport.Result result = importer.load(PilotGeoJson.read(Path.of(args[1])));
        System.out.printf("NAVI-11 UCE-FICA %s: %d edificios, %d puntos y %d tramos provisionales.%n",
                result.spaceId(), result.buildings(), result.points(), result.segments());
    }
}
