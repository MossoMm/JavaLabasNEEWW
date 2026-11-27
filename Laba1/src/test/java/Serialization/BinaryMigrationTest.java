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

/**
 * Тесты миграции через бинарный формат (ЛР №4, оценка МАКСИМУМ).
 * Проверяют, что BinaryPartySerializer корректно работает с миграциями
 * и downgrade, включая обработку MAGIC, версий и битых файлов.
 */
class BinaryMigrationTest {

    @TempDir
    Path tmp;

    private final BinaryPartySerializer serializer = new BinaryPartySerializer();

    // ==================== Helper: создание бинарных фикстур ====================

    /**
     * Создаёт бинарный файл с нужной версией схемы напрямую,
     * bypassing сериализатор (чтобы записать старую версию).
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

    /** v1 бинарный файл → загрузка → автоматическая миграция до v3. */
    @Test
    void loads_v1_bin_and_migrates_to_v3() throws Exception {
        PartyData v1 = sampleV1();
        Path file = createBinFixture(1, v1);

        PartyData loaded = serializer.load(file);

        assertEquals(3, loaded.getSchemaVersion());
        assertEquals(2, loaded.getItems().size());

        // note заполнен дефолтом
        assertEquals("", loaded.getItems().get(0).getNote());
        assertEquals("", loaded.getItems().get(1).getNote());

        // rating заполнен дефолтом
        assertEquals(5, loaded.getItems().get(0).getRating());
        assertEquals(5, loaded.getItems().get(1).getRating());

        // старые поля сохранились
        assertEquals("ART-001", loaded.getItems().get(0).getArticle());
        assertEquals("Китай", loaded.getItems().get(1).getCountry());
    }

    /** v2 бинарный файл → миграция v2→v3 (только rating). */
    @Test
    void loads_v2_bin_and_migrates_to_v3() throws Exception {
        PartyData v2 = sampleV1();
        v2.setSchemaVersion(2);
        // Добавляем note вручную (как будто файл уже v2)
        v2.getItems().forEach(it -> it.setNote("Заметка"));

        Path file = createBinFixture(2, v2);
        PartyData loaded = serializer.load(file);

        assertEquals(3, loaded.getSchemaVersion());
        assertEquals("Заметка", loaded.getItems().get(0).getNote());  // сохранено из v2
        assertEquals(5, loaded.getItems().get(0).getRating());        // дефолт v3
    }

    /** v3 бинарный файл → миграция не нужна, данные как есть. */
    @Test
    void loads_v3_bin_without_migration() throws Exception {
        PartyData v3 = sampleV3();
        Path file = createBinFixture(3, v3);

        PartyData loaded = serializer.load(file);

        assertEquals(3, loaded.getSchemaVersion());
        assertEquals("Срочная поставка", loaded.getItems().get(0).getNote());
        assertEquals(8, loaded.getItems().get(0).getRating());
    }

    /** Roundtrip v1: сохраняем v1 → загружаем → мигрируем → сохраняем как v3. */
    @Test
    void roundtrip_v1_to_v3_bin() throws Exception {
        PartyData v1 = sampleV1();
        Path fileV1 = createBinFixture(1, v1);

        // Загружаем v1, автоматически мигрирует до v3
        PartyData loaded = serializer.load(fileV1);
        assertEquals(3, loaded.getSchemaVersion());

        // Сохраняем как v3
        Path fileV3 = tmp.resolve("v3.bin");
        serializer.save(loaded, fileV3);

        // Загружаем обратно
        PartyData reloaded = serializer.load(fileV3);
        assertEquals(3, reloaded.getSchemaVersion());
        assertEquals(2, reloaded.getItems().size());
        assertEquals("", reloaded.getItems().get(0).getNote());
        assertEquals(5, reloaded.getItems().get(0).getRating());
    }

    // ==================== НЕГАТИВНЫЕ ТЕСТЫ ====================

    /** Файл из будущего (v99) → выбрасывает FUTURE_VERSION. */
    @Test
    void throwsOnFutureVersion_bin() throws Exception {
        PartyData future = new PartyData();
        future.setSchemaVersion(99);
        Path file = createBinFixture(99, future);

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(file));
        assertEquals(SerializationException.ErrorCode.FUTURE_VERSION, ex.getCode());
        assertTrue(ex.getMessage().contains("99"));
    }

    /** Неправильная сигнатура → выбрасывает WRONG_MAGIC. */
    @Test
    void throwsOnWrongMagic_bin() throws Exception {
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

    /** Пустой файл → выбрасывает EMPTY_FILE. */
    @Test
    void throwsOnEmptyFile_bin() throws Exception {
        Path file = tmp.resolve("empty.bin");
        Files.write(file, new byte[0]);

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(file));
        assertEquals(SerializationException.ErrorCode.EMPTY_FILE, ex.getCode());
    }

    /** Обрезанный файл → выбрасывает TRUNCATED_FILE. */
    @Test
    void throwsOnTruncatedFile_bin() throws Exception {
        PartyData v1 = sampleV1();
        Path fullFile = createBinFixture(1, v1);

        // Читаем только первые 20 байт (MAGIC + версия + часть count)
        byte[] fullBytes = Files.readAllBytes(fullFile);
        Path truncated = tmp.resolve("truncated.bin");
        Files.write(truncated, java.util.Arrays.copyOf(fullBytes, 20));

        SerializationException ex = assertThrows(SerializationException.class,
                () -> serializer.load(truncated));
        assertEquals(SerializationException.ErrorCode.TRUNCATED_FILE, ex.getCode());
    }

    // ==================== DOWNGGRADE ТЕСТЫ ====================

    /** Downgrade v3→v1 через бинарный формат: поля note и rating теряются. */
    @Test
    void downgrade_v3_to_v1_bin() throws Exception {
        PartyData v3 = sampleV3();
        Path fileV3 = createBinFixture(3, v3);

        // Загружаем v3
        PartyData loaded = serializer.load(fileV3);
        assertEquals(3, loaded.getSchemaVersion());

        // Downgrade до v1
        PartyData v1 = MigrationRegistry.downgrade(loaded, 1);
        assertEquals(1, v1.getSchemaVersion());
        assertNull(v1.getItems().get(0).getNote());
        assertEquals(0, v1.getItems().get(0).getRating());

        // Сохраняем v1 и загружаем обратно
        Path fileV1 = tmp.resolve("downgraded.bin");
        serializer.save(v1, fileV1);

        PartyData reloaded = serializer.load(fileV1);
        assertEquals(3, reloaded.getSchemaVersion());  // после загрузки мигрирует до v3
        assertEquals("", reloaded.getItems().get(0).getNote());  // дефолт
        assertEquals(5, reloaded.getItems().get(0).getRating()); // дефолт
    }

    /** Downgrade v3→v2: теряется rating, note сохраняется. */
    @Test
    void downgrade_v3_to_v2_bin() throws Exception {
        PartyData v3 = sampleV3();
        PartyData v2 = MigrationRegistry.downgrade(v3, 2);

        assertEquals(2, v2.getSchemaVersion());
        assertEquals("Срочная поставка", v2.getItems().get(0).getNote());  // сохранено
        assertEquals(0, v2.getItems().get(0).getRating());                 // потеряно

        // Сохраняем v2 и загружаем
        Path file = tmp.resolve("v2.bin");
        serializer.save(v2, file);

        PartyData loaded = serializer.load(file);
        assertEquals(3, loaded.getSchemaVersion());
        assertEquals("Срочная поставка", loaded.getItems().get(0).getNote());
        assertEquals(5, loaded.getItems().get(0).getRating());  // дефолт при миграции
    }

    /** Недопустимая версия downgrade (0 или 99) → выбрасывает UNSUPPORTED_VERSION. */
    @Test
    void throwsOnInvalidDowngradeVersion() {
        PartyData v3 = sampleV3();

        assertThrows(SerializationException.class,
                () -> MigrationRegistry.downgrade(v3, 0));
        assertThrows(SerializationException.class,
                () -> MigrationRegistry.downgrade(v3, 99));
    }
}