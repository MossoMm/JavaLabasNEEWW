package Serialization;

import PartyModel.ArchiveParty;
import PartyModel.ImportParty;
import PartyModel.Party;
import PartyModel.RegularParty;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;


public class PartyData implements Serializable {

    private static final long serialVersionUID = 1L;


    public static final int CURRENT_SCHEMA_VERSION = 3;

    private int schemaVersion = CURRENT_SCHEMA_VERSION;
    private List<Item> items = new ArrayList<>();

    public PartyData() { }

    public PartyData(List<Item> items) {
        this.items = items != null ? items : new ArrayList<>();
    }

    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int v) { this.schemaVersion = v; }
    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }



    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PartyData d)) return false;
        return schemaVersion == d.schemaVersion && Objects.equals(items, d.items);
    }

    @Override
    public int hashCode() { return Objects.hash(schemaVersion, items); }

    // ==================== Map-представление (для миграций) ====================

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("schemaVersion", schemaVersion);
        List<Map<String, Object>> itemsList = new ArrayList<>();
        if (items != null) {
            for (Item it : items) itemsList.add(it.toMap());
        }
        map.put("items", itemsList);
        return map;
    }

    public static PartyData fromMap(Map<String, Object> map) {
        PartyData data = new PartyData();
        data.schemaVersion = map.get("schemaVersion") != null
                ? ((Number) map.get("schemaVersion")).intValue()
                : CURRENT_SCHEMA_VERSION;
        data.items = new ArrayList<>();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsList = (List<Map<String, Object>>) map.get("items");
        if (itemsList != null) {
            for (Map<String, Object> itemMap : itemsList) {
                data.items.add(Item.fromMap(itemMap));
            }
        }
        return data;
    }



    public static PartyData from(Party[] parties) {
        List<Item> items = new ArrayList<>(parties == null ? 0 : parties.length);
        if (parties != null) {
            for (Party p : parties) {
                if (p == null) continue;
                String type = p.getTypeCode();
                String country = null, customs = null;
                if (p instanceof ImportParty ip) {
                    country = ip.getCountry();
                    customs = ip.getCustomsCode();
                }
                items.add(new Item(type, p.getArticle(), p.getName(), p.getQuantity(),
                        p.getCell(), p.getDate(), country, customs));
            }
        }
        PartyData data = new PartyData(items);
        data.setSchemaVersion(CURRENT_SCHEMA_VERSION);
        return data;
    }



    public Party[] toParties() throws SerializationException {
        List<Party> result = new ArrayList<>(items.size());
        for (Item it : items) {
            Party p = switch (it.getType() == null ? "" : it.getType()) {
                case "REGULAR" -> new RegularParty(it.getArticle(), it.getName(),
                        it.getQuantity(), it.getCell(), it.getDate());
                case "IMPORT" -> new ImportParty(it.getArticle(), it.getName(),
                        it.getQuantity(), it.getCell(), it.getDate(),
                        it.getCountry(), it.getCustomsCode());
                case "ARCHIVE" -> new ArchiveParty(it.getArticle(), it.getName(),
                        it.getQuantity(), it.getCell(), it.getDate());
                default -> throw new SerializationException(
                        SerializationException.ErrorCode.UNKNOWN_PARTY_TYPE,
                        "Неизвестный тип партии: " + it.getType());
            };
            result.add(p);
        }
        return result.toArray(new Party[0]);
    }

    // ==================== Вложенный класс Item ====================

    public static final class Item implements Serializable {
        private static final long serialVersionUID = 1L;

        private String type;
        private String article;
        private String name;
        private int quantity;
        private String cell;
        private LocalDate date;
        private String country;
        private String customsCode;
        private String note;   // v2+
        private int rating;    // v3+

        public Item() { }

        public Item(String type, String article, String name, int quantity,
                    String cell, LocalDate date, String country, String customsCode) {
            this.type = type;
            this.article = article;
            this.name = name;
            this.quantity = quantity;
            this.cell = cell;
            this.date = date;
            this.country = country;
            this.customsCode = customsCode;
        }

        // геттеры/сеттеры
        public String getType() { return type; }
        public void setType(String t) { this.type = t; }
        public String getArticle() { return article; }
        public void setArticle(String a) { this.article = a; }
        public String getName() { return name; }
        public void setName(String n) { this.name = n; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int q) { this.quantity = q; }
        public String getCell() { return cell; }
        public void setCell(String c) { this.cell = c; }
        public LocalDate getDate() { return date; }
        public void setDate(LocalDate d) { this.date = d; }
        public String getCountry() { return country; }
        public void setCountry(String c) { this.country = c; }
        public String getCustomsCode() { return customsCode; }
        public void setCustomsCode(String c) { this.customsCode = c; }
        public String getNote() { return note; }
        public void setNote(String n) { this.note = n; }
        public int getRating() { return rating; }
        public void setRating(int r) { this.rating = r; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Item it)) return false;
            return quantity == it.quantity && rating == it.rating
                    && Objects.equals(type, it.type)
                    && Objects.equals(article, it.article)
                    && Objects.equals(name, it.name)
                    && Objects.equals(cell, it.cell)
                    && Objects.equals(date, it.date)
                    && Objects.equals(nullIfEmpty(country), nullIfEmpty(it.country))
                    && Objects.equals(nullIfEmpty(customsCode), nullIfEmpty(it.customsCode))
                    && Objects.equals(nullIfEmpty(note), nullIfEmpty(it.note));
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, article, name, quantity, cell, date,
                    nullIfEmpty(country), nullIfEmpty(customsCode), nullIfEmpty(note), rating);
        }

        private static String nullIfEmpty(String s) {
            return (s == null || s.isEmpty()) ? null : s;
        }

        // ---- Map-представление ----
        public Map<String, Object> toMap() {
            Map<String, Object> m = new HashMap<>();
            m.put("type", type);
            m.put("article", article);
            m.put("name", name);
            m.put("quantity", quantity);
            m.put("cell", cell);
            m.put("date", date != null ? date.toString() : null);
            m.put("country", country);
            m.put("customsCode", customsCode);
            m.put("note", note);
            m.put("rating", rating);
            return m;
        }

        public static Item fromMap(Map<String, Object> m) {
            Item it = new Item();
            it.type = (String) m.get("type");
            it.article = (String) m.get("article");
            it.name = (String) m.get("name");
            Object q = m.get("quantity");
            it.quantity = q instanceof Number n ? n.intValue() : 0;
            it.cell = (String) m.get("cell");
            Object d = m.get("date");
            it.date = d instanceof String s && !s.isEmpty() ? LocalDate.parse(s) : null;
            it.country = (String) m.get("country");
            it.customsCode = (String) m.get("customsCode");
            it.note = (String) m.get("note");
            Object r = m.get("rating");
            it.rating = r instanceof Number n ? n.intValue() : 0;
            return it;
        }
    }
}