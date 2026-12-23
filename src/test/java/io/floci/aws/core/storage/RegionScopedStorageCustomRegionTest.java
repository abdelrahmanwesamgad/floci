package io.floci.aws.core.storage;

import io.floci.aws.core.common.RegionResolver;
import io.floci.aws.testing.StorageFactories;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegionScopedStorageCustomRegionTest {

    @TempDir
    Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"memory", "persistent", "hybrid", "wal"})
    void customRecordsAreAbsentFromTheDefaultRegionsKeyView(String mode) {
        StorageFactory factory = StorageFactories.open(directory, mode, "000000000000");
        try {
            RegionScopedStorage<String> custom = store(factory, "lab-cd-1");
            custom.put("item", "custom");
            assertEquals(Set.of(), store(factory, "us-east-1").keys());
            assertEquals(Set.of("item"), custom.keys());
            assertEquals(Set.of(new RegionScopedStorage.RegionEntry<>("lab-cd-1", "item", "custom")),
                    Set.copyOf(custom.scanEveryRegion()));
        } finally {
            factory.shutdownAll();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "persistent", "hybrid", "wal"})
    void clearingTheDefaultRegionKeepsTheCustomRegionsRecords(String mode) {
        StorageFactory factory = StorageFactories.open(directory, mode, "000000000000");
        try {
            RegionScopedStorage<String> custom = store(factory, "lab-cd-1");
            custom.put("item", "custom");
            store(factory, "us-east-1").clear();
            assertEquals(Optional.of("custom"), custom.get("item"));
        } finally {
            factory.shutdownAll();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"memory", "persistent", "hybrid", "wal"})
    void aLegacySlashBearingKeyCannotBeReadAsACustomRegionsRecord(String mode) {
        StorageFactory factory = StorageFactories.open(directory, mode, "000000000000");
        try {
            AccountAwareStorageBackend<String> legacy = factory.create(
                    "appconfig", "custom-region-records.json", new TypeReference<>() {});
            legacy.put("lab-cd-1/item", "legacy-default");
            assertEquals(Optional.empty(), store(factory, "lab-cd-1").get("item"));
            assertEquals(Optional.of("legacy-default"), store(factory, "us-east-1").get("lab-cd-1/item"));
        } finally {
            factory.shutdownAll();
        }
    }

    private static RegionScopedStorage<String> store(StorageFactory factory, String region) {
        RegionResolver resolver = mock(RegionResolver.class);
        when(resolver.getRegion()).thenReturn(region);
        when(resolver.getDefaultRegion()).thenReturn("us-east-1");
        return new RegionScopedStorage<>(factory, resolver, "appconfig", "custom-region-records.json",
                new TypeReference<Map<String, String>>() {});
    }
}
