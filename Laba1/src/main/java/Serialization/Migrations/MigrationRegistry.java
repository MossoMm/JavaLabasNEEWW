package Serialization.Migrations;

import Serialization.Migrations.MigrationV1ToV2;
import Serialization.Migrations.MigrationV2ToV3;
import Serialization.PartyData;
import Serialization.SerializationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;


public final class MigrationRegistry {

    public static final int CURRENT_VERSION = PartyData.CURRENT_SCHEMA_VERSION;

    private static final List<Function<Map<String, Object>, Map<String, Object>>> MIGRATIONS = new ArrayList<>();

    static {
        MIGRATIONS.add(map -> {
            try {
                return MigrationV1ToV2.apply(map);
            } catch (SerializationException e) {
                throw new RuntimeException(e);
            }
        });
        MIGRATIONS.add(map -> {
            try {
                return MigrationV2ToV3.apply(map);
            } catch (SerializationException e) {
                throw new RuntimeException(e);
            }
        });
    }

    private MigrationRegistry() { }


    public static PartyData migrate(PartyData data) throws SerializationException {
        if (data == null) {
            throw new SerializationException(SerializationException.ErrorCode.MIGRATION_FAILED,
                    "Данные для миграции пусты");
        }

        int from = data.getSchemaVersion();
        int to = CURRENT_VERSION;

        if (from > to) {
            throw new SerializationException(SerializationException.ErrorCode.FUTURE_VERSION,
                    "Файл из будущего: версия " + from + ", текущая " + to);
        }
        if (from == to) return data;  // no-op

        Map<String, Object> map = data.toMap();

        for (int v = from; v < to; v++) {
            try {
                map = MIGRATIONS.get(v - 1).apply(map);
            } catch (Exception e) {
                throw new SerializationException(SerializationException.ErrorCode.MIGRATION_FAILED,
                        "Ошибка миграции с v" + v + " на v" + (v + 1) + ": " + e.getMessage(), e);
            }
        }

        return PartyData.fromMap(map);
    }


    public static PartyData downgrade(PartyData data, int targetVersion) throws SerializationException {
        if (targetVersion < 1 || targetVersion > CURRENT_VERSION) {
            throw new SerializationException(SerializationException.ErrorCode.UNSUPPORTED_VERSION,
                    "Недопустимая целевая версия: " + targetVersion);
        }
        if (targetVersion == data.getSchemaVersion()) return data;

        Map<String, Object> map = data.toMap();
        map.put("schemaVersion", targetVersion);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) map.get("items");
        if (items != null) {
            for (Map<String, Object> item : items) {
                if (targetVersion < 3) item.remove("rating");
                if (targetVersion < 2) item.remove("note");
            }
        }

        return PartyData.fromMap(map);
    }
}