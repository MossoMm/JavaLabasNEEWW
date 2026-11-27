package Serialization;

import PartyModel.AppConstants;
import Serialization.Migrations.MigrationRegistry;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class BinaryPartySerializer implements Serializer<PartyData> {

    @Override public String format()    { return "bin"; }
    @Override public String extension() { return ".bin"; }

    @Override
    public void save(PartyData data, Path file) throws IOException, SerializationException {
        if (data == null) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR, "Данные пусты");
        }
        // Сохраняем ровно ту версию, которая стоит в объекте (для downgrade)
        try (OutputStream raw = Files.newOutputStream(file);
             ObjectOutputStream out = new ObjectOutputStream(raw)) {

            out.writeInt(AppConstants.MAGIC);
            out.writeInt(data.getSchemaVersion());
            out.writeObject(data.toMap());  // сериализуем Map, а не объект — даёт обратную совместимость

        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Ошибка записи: " + e.getMessage(), e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public PartyData load(Path file) throws IOException, SerializationException {
        if (!Files.exists(file) || Files.size(file) == 0) {
            throw new SerializationException(SerializationException.ErrorCode.EMPTY_FILE,
                    "Файл пуст или не найден: " + file);
        }

        Map<String, Object> map;
        int version;
        try (InputStream raw = Files.newInputStream(file);
             ObjectInputStream in = new ObjectInputStream(raw)) {

            int magic = in.readInt();
            if (magic != AppConstants.MAGIC) {
                throw new SerializationException(SerializationException.ErrorCode.WRONG_MAGIC,
                        String.format("Неверная сигнатура: 0x%08X", magic));
            }

            version = in.readInt();
            map = (Map<String, Object>) in.readObject();

        } catch (SerializationException e) {
            throw e;
        } catch (ClassNotFoundException e) {
            throw new SerializationException(SerializationException.ErrorCode.INVALID_JSON,
                    "Неизвестный класс в файле", e);
        } catch (java.io.EOFException e) {
            throw new SerializationException(SerializationException.ErrorCode.TRUNCATED_FILE,
                    "Файл обрезан", e);
        } catch (java.io.UTFDataFormatException e) {
            throw new SerializationException(SerializationException.ErrorCode.TRUNCATED_FILE,
                    "Повреждённая строка", e);
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Ошибка чтения: " + e.getMessage(), e);
        }

        PartyData data = PartyData.fromMap(map);
        data.setSchemaVersion(version);

        int to = PartyData.CURRENT_SCHEMA_VERSION;
        if (version > to) {
            throw new SerializationException(SerializationException.ErrorCode.FUTURE_VERSION,
                    "Файл из будущего: v" + version + ", текущая v" + to);
        }
        if (version < to) {
            data = MigrationRegistry.migrate(data);
        }
        return data;
    }
}