package Serialization;

/**
 * Единое исключение для всех сбоев сериализации/миграции.
 */
public class SerializationException extends Exception {

    public enum ErrorCode {
        WRONG_MAGIC("Неверная сигнатура файла (это не складской .bin)"),
        UNSUPPORTED_VERSION("Неподдерживаемая версия формата"),
        FUTURE_VERSION("Файл из будущего: версия выше текущей"),
        TRUNCATED_FILE("Файл обрезан / повреждён"),
        EMPTY_FILE("Файл пуст"),
        INVALID_JSON("JSON повреждён или не соответствует схеме"),
        UNKNOWN_PARTY_TYPE("Неизвестный тип партии в данных"),
        IO_ERROR("Ошибка ввода-вывода"),
        INVALID_FIELD("Неверно заполнено поле при миграции"),
        MIGRATION_FAILED("Ошибка миграции данных");

        private final String description;
        ErrorCode(String d) { this.description = d; }
        public String getDescription() { return description; }
    }

    private final ErrorCode code;

    public SerializationException(ErrorCode code) {
        super(code.getDescription());
        this.code = code;
    }

    public SerializationException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public SerializationException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public ErrorCode getCode() { return code; }
}