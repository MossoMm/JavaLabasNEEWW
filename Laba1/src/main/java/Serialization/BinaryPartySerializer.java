package Serialization;

import PartyModel.AppConstants;
import Serialization.Migrations.MigrationRegistry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


class BinaryPartySerializerTest {

    private final BinaryPartySerializer serializer = new BinaryPartySerializer();

    @TempDir
    Path tmp;

    // ==================== Helper: создание фикстур ====================

    /**
     * Создаёт бинарный файл с заданной версией и данными напрямую,
     * bypassing сериализатор (чтобы записать старую/битую версию).
     */
    private Path createBinFixture(int version, PartyData data) throws Exception {
        data.setSchemaVersion(version);
        Path file = tmp.resolve("v" + version + ".bin");
        try (OutputStream raw = Files.newOutputStream(file);
             ObjectOutputStream out = new ObjectOutputStream(raw)) {
            out.writeInt(AppConstants.MAGIC);
            out.writeInt(version);
            out.writeObject(data.toMap());
        }
        return file;
    }

    /** Создаёт тестовые данные v1 (без note и rating). */
    private PartyData sampleV1() {
        PartyData data = new PartyData();
        data.setSchemaVersion(1);

        PartyData.Item item1 = new PartyData.Item();
        item1.setType("REGULAR");
        item1.setArticle("ART-001");
        item1.setName("Деталь А");
        item1.setQuantity(10);
        item1.setCell("A-1-1");
        item1.setDate(LocalDate.of(2025, 1, 15));
        item1.setCountry(null);
        item1.setCustomsCode(null);

        PartyData.Item item2 = new PartyData.Item();
        item2.setType("IMPORT");
        item2.setArticle("ART-100");
        item2.setName("Компонент Г");
        item2.setQuantity(50);
        item2.setCell("D-4-5");
        item2.setDate(LocalDate.of(2025, 3, 1));
        item2.setCountry("Китай");
        item2.setCustomsCode("53010000");

        data.getItems().add(item1);
        data.getItems().add(item2);
        return data;
    }

    /** Создаёт тестовые данные v3 (с note и rating). */
    private PartyData sampleV3() {
        PartyData data = new PartyData();
        data.setSchemaVersion(3);

        PartyData.Item item = new PartyData.Item();
        item.setType("REGULAR");
        item.setArticle("ART-001");
        item.setName("Деталь А");
        item.setQuantity(10);
        item.setCell("A-1-1");
        item.setDate(LocalDate.of(2025, 1, 15));
        item.setNote("Срочная поставка");
        item.setRating(8);

        data.getItems().add(item);
        return data;
    }

    // ==================== ПОЗИТИВНЫЕ ТЕСТЫ ====================


    @Test
    void roundtrip_returnsEqualData() throws Exception {
        PartyData original = sampleV3();
        Path file = tmp.resolve("out.bin");

        serializer.save(original, file);
        PartyData loaded = serializer.load(file);

        assertEquals(original, loaded);
        assertEquals(AppConstants.MAGIC, readMagic(file));
        assertEquals(PartyData.CURRENT_SCHEMA_VERSION, loaded.getSchemaVersion());
        assertEquals(1, loaded.getItems().size());
        assertEquals("Срочная поставка", loaded.getItems().get(0).getNote());
        assertEquals(8, loaded.getItems().get(0).getRating());
    }

    /** Загрузка эталонного v3-файла, созданного программно. */
    @Test
    void loadsReferenceBinFile() throws Exception {
        PartyData v3 = sampleV3();
        // Добавим ещё 2 записи, чтобы было 3 (как в оригинальном тесте)
        PartyData.Item imp = new PartyData.Item();
        imp.setType("IMPORT");
        imp.setArticle("ART-200");
        imp.setName("Импорт Б");
        imp.setQuantity(25);
        imp.setCell("B-2-3");
        imp.setDate(LocalDate.of(2025, 2, 10));
        imp.setCountry("Китай");
        imp.setCustomsCode("53010000");
        imp.setNote("");
        imp.setRating(5);
        v3.getItems().add(imp);

        PartyData.Item reg = new PartyData.Item();
        reg.setType("REGULAR");
        reg.setArticle("ART-300");
        reg.setName("Обычная В");
        reg.setQuantity(7);
        reg.setCell("C-1-1");
        reg.setDate(LocalDate.of(2025, 4, 5));
        reg.setNote("");
        reg.setRating(5);
        v3.getItems().add(reg);

        Path file = createBinFixture(3, v3);
        PartyData loaded = serializer.load(file);

        assertEquals(PartyData.CURRENT_SCHEMA_VERSION, loaded.getSchemaVersion());
        assertEquals(3, loaded.getItems().size());

        // Импортная партия — на 2-й позиции (индекс 1), проверяем доп. поля
        PartyData.Item loadedImp = loaded.getItems().get(1);
        assertEquals("IMPORT", loadedImp.getType());
        assertEquals("Китай", loadedImp.getCountry());
        assertEquals("53010000", loadedImp.getCustomsCode());
    }

    @Test
    void loadsV1FileAndMigratesToV3() throws Exception {
        PartyData v1 = sampleV1();
        Path file = createBinFixture(1, v1);

        PartyData loaded = serializer.load(file);

        assertEquals(PartyData.CURRENT_SCHEMA_VERSION, loaded.getSchemaVersion());
        assertEquals(2, loaded.getItems().size());
        // note и rating заполнены дефолтами миграции
        assertEquals("", loaded.getItems().get(0).getNote());
        assertEquals(5, loaded.getItems().get(0).getRating());
        // старые поля сохранились
        assertEquals("ART-001", loaded.getItems().get(0).getArticle());
        assertEquals("Китай", loaded.getItems().get(1).getCountry());
    }


    @Test
    void throwsOnWrongMagic() throws Exception {
        Path file = tmp.resolve("wrong_magic.bin");
        try (OutputStream raw = Files.newOutputStream(file);
             ObjectOutputStream out = new ObjectOutputStream(raw)) {
            out.writeInt(0xDEADBEEF);  // неправильный MAGIC
            out.writeInt(1);
            out.writeObject(new HashMap<>());
        }

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(file));
        assertEquals(SerializationException.ErrorCode.WRONG_MAGIC, ex.getCode());
    }


    @Test
    void throwsOnFutureVersion() throws Exception {
        PartyData future = new PartyData();
        future.setSchemaVersion(99);
        Path file = createBinFixture(99, future);

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(file));
        assertEquals(SerializationException.ErrorCode.FUTURE_VERSION, ex.getCode());
    }


    @Test
    void throwsOnTruncatedFile() throws Exception {
        PartyData v1 = sampleV1();
        Path fullFile = createBinFixture(1, v1);

        byte[] fullBytes = Files.readAllBytes(fullFile);
        Path truncated = tmp.resolve("truncated.bin");
        Files.write(truncated, java.util.Arrays.copyOf(fullBytes, 20));

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(truncated));
        assertEquals(SerializationException.ErrorCode.TRUNCATED_FILE, ex.getCode());
    }

    @Test
    void throwsOnEmptyFile() throws Exception {
        Path empty = tmp.resolve("empty.bin");
        Files.write(empty, new byte[0]);

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(empty));
        assertEquals(SerializationException.ErrorCode.EMPTY_FILE, ex.getCode());
    }




    private static int readMagic(Path file) throws Exception {
        try (var in = java.nio.channels.FileChannel.open(file)) {
            var buf = java.nio.ByteBuffer.allocate(4);
            in.read(buf);
            buf.flip();
            return buf.getInt();
        }
    }
}
