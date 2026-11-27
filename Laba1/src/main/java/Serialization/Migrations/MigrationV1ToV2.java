package Serialization.Migrations;

import Serialization.SerializationException;

import java.util.List;
import java.util.Map;


public final class MigrationV1ToV2 {

    private MigrationV1ToV2() { }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> apply(Map<String, Object> record) throws SerializationException {
        if (record == null) {
            throw new SerializationException(SerializationException.ErrorCode.MIGRATION_FAILED,
                    "Пустая запись при миграции v1→v2");
        }

        Object itemsObj = record.get("items");
        if (itemsObj instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map)) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Элемент items не является объектом");
                }
                Map<String, Object> item = (Map<String, Object>) o;

                if (item.get("type") == null || ((String) item.get("type")).isBlank()) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Поле type не должно быть пустым (запись: " + item.get("article") + ")");
                }
                if (item.get("article") == null || ((String) item.get("article")).isBlank()) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Поле article не должно быть пустым");
                }

                item.putIfAbsent("note", "");  // дефолт, НЕ null
            }
        }

        record.put("schemaVersion", 2);
        return record;
    }
}