package ec.navispace.modules.spatial.application;

import java.util.List;
import java.util.UUID;

public final class PilotImport {
    private final Writer writer;

    public PilotImport(Writer writer) {
        this.writer = writer;
    }

    public Result load(Dataset dataset) {
        return new Result(writer.write(dataset), dataset.buildings().size(), dataset.points().size(),
                dataset.segments().size());
    }

    public interface Writer {
        UUID write(Dataset dataset);
    }

    public record Dataset(String manifest, List<Feature> buildings, List<NavigationPoint> points,
                          List<Segment> segments) {}

    public record Feature(String key, String name, String geometry, String sourceProperties) {}

    public record NavigationPoint(Feature feature, String role, String placeKey) {}

    public record Segment(Feature feature, String fromKey, String toKey, boolean bidirectional, Boolean stepFree) {}

    public record Result(UUID spaceId, int buildings, int points, int segments) {}
}
