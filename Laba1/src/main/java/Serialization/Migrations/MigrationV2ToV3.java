package Serialization.Migrations;

import Serialization.SerializationException;

import java.util.List;
import java.util.Map;


public final class MigrationV2ToV3 {

    private MigrationV2ToV3() { }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> apply(Map<String, Object> record) throws SerializationException {
        if (record == null) {
            throw new SerializationException(SerializationException.ErrorCode.MIGRATION_FAILED,
                    "Пустая запись при миграции v2→v3");
        }

        Object itemsObj = record.get("items");
        if (itemsObj instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map)) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Элемент items не является объектом");
                }
                Map<String, Object> item = (Map<String, Object>) o;

                if (item.get("note") == null) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Поле note не должно быть null (запись: " + item.get("article") + ")");
                }
                Object q = item.get("quantity");
                if (q instanceof Number n && n.intValue() < 0) {
                    throw new SerializationException(SerializationException.ErrorCode.INVALID_FIELD,
                            "Отрицательное quantity (запись: " + item.get("article") + ")");
                }

                item.putIfAbsent("rating", 5);  // дефолт
            }
        }

        record.put("schemaVersion", 3);
        return record;
    }
}