package Serialization;

import Serialization.Migrations.MigrationRegistry;
import Serialization.Migrations.MigrationV1ToV2;
import Serialization.Migrations.MigrationV2ToV3;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


class JsonMigrationTest {

    @TempDir Path tmp;

    private PartyData loadFixture(String name) throws Exception {
        return new JsonPartySerializer().load(
                Path.of("src/test/resources/migration/" + name));
    }

    // ---------- ПОЗИТИВНЫЕ ----------

    @Test
    void migrates_v1_to_v2_fills_default_note() throws Exception {
        PartyData v1 = loadFixture("warehouse-v1.json");
        assertEquals(1, v1.getSchemaVersion());

        PartyData v2 = MigrationRegistry.migrate(
                new PartyData(v1.getItems()) {{ setSchemaVersion(1); }});
        // проще: через реестр
        PartyData migrated = MigrationRegistry.migrate(v1);

        assertEquals(2, migrated.getSchemaVersion());
        assertEquals("", migrated.getItems().get(0).getNote());
        assertEquals("ART-001", migrated.getItems().get(0).getArticle());
    }

    @Test
    void migrates_v1_to_v3_through_chain() throws Exception {
        PartyData v1 = loadFixture("warehouse-v1.json");
        PartyData v3 = MigrationRegistry.migrate(v1);

        assertEquals(3, v3.getSchemaVersion());
        assertEquals(2, v3.getItems().size());
        assertEquals("", v3.getItems().get(0).getNote());
        assertEquals(5, v3.getItems().get(0).getRating());
    }

    @Test
    void no_migration_when_version_is_current() throws Exception {
        PartyData v3 = loadFixture("warehouse-v3.json");
        PartyData result = MigrationRegistry.migrate(v3);
        assertSame(v3, result);
    }

    @Test
    void downgrade_v3_to_v1_loses_new_fields() throws Exception {
        PartyData v3 = loadFixture("warehouse-v3.json");
        PartyData v1 = MigrationRegistry.downgrade(v3, 1);

        assertEquals(1, v1.getSchemaVersion());
        assertNull(v1.getItems().get(0).getNote());
        assertEquals(0, v1.getItems().get(0).getRating());
    }

    // ---------- НЕГАТИВНЫЕ ----------

    @Test
    void throwsOnFutureVersion() throws Exception {
        PartyData future = loadFixture("warehouse-future.json");
        SerializationException ex = assertThrows(SerializationException.class,
                () -> MigrationRegistry.migrate(future));
        assertEquals(SerializationException.ErrorCode.FUTURE_VERSION, ex.getCode());
    }

    @Test
    void throwsOnInvalidFieldDuringV1toV2() {
        Map<String, Object> broken = new HashMap<>();
        broken.put("schemaVersion", 1);
        Map<String, Object> item = new HashMap<>();
        item.put("type", null);  // невалидно
        item.put("article", "ART-X");
        broken.put("items", List.of(item));

        PartyData data = PartyData.fromMap(broken);
        SerializationException ex = assertThrows(SerializationException.class,
                () -> MigrationRegistry.migrate(data));
        assertEquals(SerializationException.ErrorCode.INVALID_FIELD, ex.getCode());
    }

    @Test
    void throwsOnNegativeQuantityDuringV2toV3() {
        PartyData data = new PartyData();
        data.setSchemaVersion(2);
        PartyData.Item it = new PartyData.Item();
        it.setType("REGULAR"); it.setArticle("A"); it.setNote("ok");
        it.setQuantity(-5);
        data.getItems().add(it);

        SerializationException ex = assertThrows(SerializationException.class,
                () -> MigrationRegistry.migrate(data));
        assertEquals(SerializationException.ErrorCode.INVALID_FIELD, ex.getCode());
    }

    @Test
    void throwsOnInvalidTargetVersionInDowngrade() {
        PartyData v3 = new PartyData();
        v3.setSchemaVersion(3);
        assertThrows(SerializationException.class,
                () -> MigrationRegistry.downgrade(v3, 99));
    }
}