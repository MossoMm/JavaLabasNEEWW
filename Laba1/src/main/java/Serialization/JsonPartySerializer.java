package Serialization;

import Serialization.Migrations.MigrationRegistry;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class JsonPartySerializer implements Serializer<PartyData> {

    private final ObjectMapper mapper;

    public JsonPartySerializer() {
        this.mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
    }

    @Override public String format()    { return "json"; }
    @Override public String extension() { return ".json"; }

    @Override
    public void save(PartyData data, Path file) throws IOException, SerializationException {
        if (data == null) {
            throw new SerializationException(SerializationException.ErrorCode.INVALID_JSON, "data is null");
        }
        // Сохраняем ровно ту версию, которая стоит в объекте (важно для downgrade!)
        try {
            Map<String, Object> map = data.toMap();
            mapper.writeValue(file.toFile(), map);
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Не удалось записать JSON: " + e.getMessage(), e);
        }
    }

    @Override
    public PartyData load(Path file) throws IOException, SerializationException {
        if (!Files.exists(file) || Files.size(file) == 0) {
            throw new SerializationException(SerializationException.ErrorCode.EMPTY_FILE,
                    "JSON-файл пуст или не существует: " + file);
        }

        Map<String, Object> map;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> raw = mapper.readValue(file.toFile(), Map.class);
            map = raw;
        } catch (MismatchedInputException e) {
            throw new SerializationException(SerializationException.ErrorCode.INVALID_JSON,
                    "JSON не соответствует схеме: " + e.getOriginalMessage(), e);
        } catch (JsonProcessingException e) {
            throw new SerializationException(SerializationException.ErrorCode.INVALID_JSON,
                    "JSON повреждён: " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Ошибка чтения JSON: " + e.getMessage(), e);
        }

        PartyData data = PartyData.fromMap(map);


        int from = data.getSchemaVersion();
        int to = PartyData.CURRENT_SCHEMA_VERSION;
        if (from > to) {
            throw new SerializationException(SerializationException.ErrorCode.FUTURE_VERSION,
                    "Файл из будущего: v" + from + ", текущая v" + to);
        }
        if (from < to) {
            data = MigrationRegistry.migrate(data);
        }
        return data;
    }
}