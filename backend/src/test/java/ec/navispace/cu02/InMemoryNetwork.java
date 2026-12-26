package ec.navispace.cu02;

import ec.navispace.cu02.Scenario.NetworkReader;
import ec.navispace.cu02.Scenario.Snapshot;
import java.util.Map;
import java.util.UUID;

final class InMemoryNetwork implements NetworkReader {
    record Key(UUID space, UUID place) {}

    private final Map<Key, Snapshot> snapshots;

    InMemoryNetwork(Map<Key, Snapshot> snapshots) {
        this.snapshots = Map.copyOf(snapshots);
    }

    @Override
    public Snapshot read(UUID space, UUID place) {
        return snapshots.get(new Key(space, place));
    }
}
