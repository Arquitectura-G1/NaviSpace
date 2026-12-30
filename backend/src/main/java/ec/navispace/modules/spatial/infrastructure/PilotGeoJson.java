package ec.navispace.modules.spatial.infrastructure;

import ec.navispace.modules.spatial.application.PilotImport.Dataset;
import ec.navispace.modules.spatial.application.PilotImport.Feature;
import ec.navispace.modules.spatial.application.PilotImport.NavigationPoint;
import ec.navispace.modules.spatial.application.PilotImport.Segment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class PilotGeoJson {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private PilotGeoJson() {}

    public static Dataset read(Path directory) throws IOException {
        JsonNode manifest = readJson(directory.resolve("manifest.json"));
        if (!"UCE-FICA".equals(text(manifest, "physicalSpaceRef"))
                || !"EPSG:4326".equals(text(manifest, "coordinateReferenceSystem"))
                || !"UNVERIFIED".equals(text(manifest, "verificationStatus"))) {
            throw new IllegalArgumentException("Se requiere un manifiesto provisional WGS84 de UCE-FICA.");
        }
        text(manifest, "datasetVersion");
        text(manifest, "attribution");
        LocalDate.parse(text(manifest, "sourceDate"));
        LocalDate.parse(text(manifest, "extractionDate"));
        for (String field : List.of("sources", "licenses")) {
            if (!manifest.path(field).isArray() || manifest.path(field).isEmpty()) {
                throw new IllegalArgumentException("Falta " + field + " en el manifiesto del piloto.");
            }
            for (JsonNode entry : manifest.path(field)) {
                if (!entry.isString() || entry.stringValue().isBlank()) {
                    throw new IllegalArgumentException("Valor de procedencia inválido en " + field + ".");
                }
            }
        }

        Set<String> keys = new HashSet<>();
        List<Feature> buildings = features(directory, "buildings.geojson").stream()
                .map(node -> feature(node, "Polygon", true, keys)).toList();
        List<NavigationPoint> points = features(directory, "points.geojson").stream().map(node -> {
            Feature feature = feature(node, "Point", true, keys);
            JsonNode properties = node.path("properties");
            String role = text(properties, "role");
            String placeKey = properties.hasNonNull("placeKey") ? text(properties, "placeKey") : null;
            if ("ACCESS".equals(role) && placeKey == null) {
                throw new IllegalArgumentException("El acceso " + feature.key() + " debe referenciar un lugar.");
            }
            return new NavigationPoint(feature, role, placeKey);
        }).toList();
        List<Segment> segments = features(directory, "edges.geojson").stream().map(node -> {
            Feature feature = feature(node, "LineString", false, keys);
            JsonNode properties = node.path("properties");
            JsonNode stepFree = properties.path("stepFree");
            if (flag(properties, "verified") || !(stepFree.isNull() || stepFree.isBoolean())) {
                throw new IllegalArgumentException("Estado de verificación o movilidad inválido en " + feature.key());
            }
            return new Segment(feature, text(properties, "fromKey"), text(properties, "toKey"),
                    flag(properties, "bidirectional"), stepFree.isNull() ? null : stepFree.booleanValue());
        }).toList();
        return new Dataset(manifest.toString(), buildings, points, segments);
    }

    private static List<JsonNode> features(Path directory, String filename) throws IOException {
        JsonNode root = readJson(directory.resolve(filename));
        if (!"FeatureCollection".equals(root.path("type").asString("")) || root.has("crs")
                || !root.path("features").isArray()) {
            throw new IllegalArgumentException(filename + " debe ser una FeatureCollection WGS84.");
        }
        return StreamSupport.stream(root.path("features").spliterator(), false).toList();
    }

    private static JsonNode readJson(Path file) throws IOException {
        return JSON.readTree(Files.readString(file));
    }

    private static Feature feature(JsonNode node, String geometryType, boolean named, Set<String> keys) {
        JsonNode properties = node.path("properties");
        JsonNode geometry = node.path("geometry");
        String key = text(properties, "key");
        if (!keys.add(key) || !"Feature".equals(node.path("type").asString("")) || node.has("crs")
                || !geometryType.equals(geometry.path("type").asString("")) || geometry.has("crs")
                || !geometry.path("coordinates").isArray()) {
            throw new IllegalArgumentException("Elemento duplicado o geometría inválida para " + key);
        }
        return new Feature(key, named ? text(properties, "name") : null, geometry.toString(), properties.toString());
    }

    private static String text(JsonNode object, String field) {
        JsonNode value = object.path(field);
        if (!value.isString() || value.stringValue().isBlank()) {
            throw new IllegalArgumentException("Falta un valor de texto para " + field + ".");
        }
        return value.stringValue();
    }

    private static boolean flag(JsonNode object, String field) {
        JsonNode value = object.path(field);
        if (!value.isBoolean()) {
            throw new IllegalArgumentException("Falta un valor booleano para " + field + ".");
        }
        return value.booleanValue();
    }
}
