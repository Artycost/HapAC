package ru.freakMedka.manager;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import ru.freakMedka.FreakMedka;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Хранение и выдача лута для ваз, рассадников, хранилищ и бочек.
 */
public class LootManager {

    private final FreakMedka plugin;
    private final Map<String, LootPool> pools = new LinkedHashMap<>();

    public LootManager(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public void load() {
        pools.clear();
        ensureDefaults();

        ConfigurationSection root = plugin.getConfig().getConfigurationSection("loot");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection poolSection = root.getConfigurationSection(key);
            if (poolSection == null) {
                continue;
            }
            LootPool pool = new LootPool(key);
            ConfigurationSection items = poolSection.getConfigurationSection("items");
            if (items != null) {
                for (String id : items.getKeys(false)) {
                    ConfigurationSection item = items.getConfigurationSection(id);
                    if (item == null) {
                        continue;
                    }
                    ItemStack stack = parseItem(item, "item");
                    double weight = item.getDouble("weight", 1.0);
                    if (stack != null && weight > 0) {
                        pool.add(new LootEntry(id, stack, weight));
                    }
                }
            } else if (poolSection.isList("items")) {
                List<Map<?, ?>> list = poolSection.getMapList("items");
                int idx = 0;
                for (Map<?, ?> map : list) {
                    Object itemObj = map.get("item");
                    ItemStack stack = null;
                    if (itemObj instanceof ItemStack is) {
                        stack = is;
                    } else if (itemObj instanceof Map<?, ?> m) {
                        try {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> cast = (Map<String, Object>) m;
                            stack = ItemStack.deserialize(cast);
                        } catch (Exception ignored) {}
                    }
                    if (stack != null) {
                        Object weightObj = map.get("weight");
                        double weight = 1.0;
                        if (weightObj instanceof Number n) {
                            weight = n.doubleValue();
                        }
                        pool.add(new LootEntry("item" + idx++, stack, weight));
                    }
                }
            }
            String norm = normalizePoolName(key);
            if (pool.entries().isEmpty()) {
                populateDefaultEntries(pool, norm);
            }
            pools.put(norm, pool);
            pools.put(key, pool);
        }

        // Гарантируем, что все стандартные пулы существуют и не пусты
        for (String defName : List.of("barrel", "vazi", "rassadnik", "hraniliche", "zloehraniliche")) {
            pools.computeIfAbsent(defName, k -> {
                LootPool p = new LootPool(defName);
                populateDefaultEntries(p, defName);
                return p;
            });
        }
    }

    private ItemStack parseItem(ConfigurationSection item, String path) {
        if (item == null) return null;
        Object raw = item.get(path);
        if (raw instanceof ItemStack is) {
            return is;
        }
        if (raw instanceof ConfigurationSection cs) {
            try {
                return ItemStack.deserialize(cs.getValues(true));
            } catch (Exception ignored) {}
        }
        if (raw instanceof Map<?, ?> map) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> cast = (Map<String, Object>) map;
                return ItemStack.deserialize(cast);
            } catch (Exception ignored) {}
        }
        return item.getItemStack(path);
    }

    /**
     * Проверяет, чтобы базовые наборы лута всегда присутствовали в конфиге.
     */
    private void ensureDefaults() {
        boolean modified = false;
        InputStream defStream = plugin.getResource("config.yml");
        if (defStream != null) {
            YamlConfiguration defConfig = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defStream, StandardCharsets.UTF_8));
            ConfigurationSection defLoot = defConfig.getConfigurationSection("loot");
            if (defLoot != null) {
                ConfigurationSection root = plugin.getConfig().getConfigurationSection("loot");
                if (root == null) {
                    plugin.getConfig().set("loot", defLoot);
                    modified = true;
                } else {
                    for (String poolKey : defLoot.getKeys(false)) {
                        if (!root.contains(poolKey)) {
                            plugin.getConfig().set("loot." + poolKey, defLoot.get(poolKey));
                            modified = true;
                        }
                    }
                }
            }
        }
        if (modified) {
            plugin.saveConfig();
        }
    }

    public LootPool pool(String name) {
        if (name == null) {
            return null;
        }
        String normalized = normalizePoolName(name);
        LootPool pool = pools.get(normalized);
        if (pool == null || pool.entries().isEmpty()) {
            return getOrCreatePool(normalized);
        }
        return pool;
    }

    public LootPool getOrCreatePool(String name) {
        String normalized = normalizePoolName(name);
        LootPool existing = pools.get(normalized);
        if (existing != null && !existing.entries().isEmpty()) {
            return existing;
        }
        if (existing == null) {
            existing = new LootPool(normalized);
            pools.put(normalized, existing);
        }
        if (existing.entries().isEmpty()) {
            populateDefaultEntries(existing, normalized);
            savePool(normalized);
        }
        return existing;
    }

    private void populateDefaultEntries(LootPool pool, String normalized) {
        switch (normalized) {
            case "barrel" -> {
                pool.add(new LootEntry("iron", new ItemStack(Material.IRON_INGOT, 4), 25));
                pool.add(new LootEntry("gold", new ItemStack(Material.GOLD_INGOT, 2), 15));
                pool.add(new LootEntry("bread", new ItemStack(Material.BREAD, 6), 30));
                pool.add(new LootEntry("arrow", new ItemStack(Material.ARROW, 8), 20));
                pool.add(new LootEntry("copper", new ItemStack(Material.COPPER_INGOT, 5), 25));
                pool.add(new LootEntry("apple", new ItemStack(Material.GOLDEN_APPLE, 1), 5));
                pool.add(new LootEntry("key", new ItemStack(Material.TRIAL_KEY, 1), 8));
            }
            case "vazi" -> {
                pool.add(new LootEntry("emerald", new ItemStack(Material.EMERALD, 1), 20));
                pool.add(new LootEntry("iron", new ItemStack(Material.IRON_INGOT, 2), 30));
                pool.add(new LootEntry("copper", new ItemStack(Material.COPPER_INGOT, 3), 35));
                pool.add(new LootEntry("bread", new ItemStack(Material.BREAD, 2), 25));
            }
            case "rassadnik" -> {
                pool.add(new LootEntry("emerald", new ItemStack(Material.EMERALD, 2), 20));
                pool.add(new LootEntry("iron", new ItemStack(Material.IRON_INGOT, 3), 30));
                pool.add(new LootEntry("key", new ItemStack(Material.TRIAL_KEY, 1), 15));
                pool.add(new LootEntry("ominous_key", new ItemStack(Material.OMINOUS_TRIAL_KEY, 1), 8));
                pool.add(new LootEntry("apple", new ItemStack(Material.GOLDEN_APPLE, 1), 10));
            }
            case "hraniliche" -> {
                pool.add(new LootEntry("diamond", new ItemStack(Material.DIAMOND, 1), 10));
                pool.add(new LootEntry("iron_block", new ItemStack(Material.IRON_BLOCK, 1), 20));
                pool.add(new LootEntry("emerald", new ItemStack(Material.EMERALD, 4), 25));
                pool.add(new LootEntry("apple", new ItemStack(Material.GOLDEN_APPLE, 1), 10));
                pool.add(new LootEntry("crossbow", new ItemStack(Material.CROSSBOW, 1), 15));
            }
            case "zloehraniliche" -> {
                pool.add(new LootEntry("netherite", new ItemStack(Material.NETHERITE_SCRAP, 1), 5));
                pool.add(new LootEntry("diamond_block", new ItemStack(Material.DIAMOND_BLOCK, 1), 10));
                pool.add(new LootEntry("enchanted_apple", new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 1), 5));
                pool.add(new LootEntry("heavy_core", new ItemStack(Material.HEAVY_CORE, 1), 3));
            }
        }
    }

    public Set<String> getPoolNames() {
        return new LinkedHashSet<>(pools.keySet());
    }

    public String normalizePoolName(String name) {
        if (name == null) {
            return "barrel";
        }
        String lower = name.toLowerCase(Locale.ROOT).trim();
        return switch (lower) {
            case "baarriel", "barriel", "bochka", "бочка", "barrel", "barrels", "barrelss", "бочки" -> "barrel";
            case "vaza", "ваза", "вазы", "vazi", "vaze" -> "vazi";
            case "spawner", "рассадник", "рассадники", "rassadnik", "rassadniki" -> "rassadnik";
            case "vault", "хранилище", "хранилища", "hraniliche", "hranilishe" -> "hraniliche";
            case "ominous", "злоехранилище", "злое_хранилище", "злоехранилища", "zloehraniliche", "zloe_hraniliche" -> "zloehraniliche";
            default -> lower;
        };
    }

    public void savePool(String name) {
        String normalized = normalizePoolName(name);
        LootPool pool = pools.get(normalized);
        if (pool == null) {
            return;
        }
        ConfigurationSection section = plugin.getConfig().createSection("loot." + normalized + ".items");
        int i = 0;
        for (LootEntry entry : pool.entries()) {
            ConfigurationSection itemSec = section.createSection("item" + i++);
            itemSec.set("item", entry.stack());
            itemSec.set("weight", entry.weight());
        }
        plugin.saveConfig();
    }

    public Map<String, LootPool> pools() {
        return pools;
    }

    public static class LootEntry {
        private final String id;
        private final ItemStack stack;
        private double weight;

        public LootEntry(String id, ItemStack stack, double weight) {
            this.id = id;
            this.stack = stack.clone();
            this.weight = weight;
        }

        public String id() {
            return id;
        }

        public ItemStack stack() {
            return stack.clone();
        }

        public double weight() {
            return weight;
        }

        public void setWeight(double weight) {
            this.weight = weight;
        }
    }

    public static class LootPool {
        private final String name;
        private final List<LootEntry> entries = new ArrayList<>();
        private double totalWeight = 0;

        public LootPool(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        public void add(LootEntry entry) {
            entries.add(entry);
            recalculate();
        }

        public void remove(String id) {
            entries.removeIf(e -> e.id().equals(id));
            recalculate();
        }

        public void setWeight(String id, double weight) {
            for (LootEntry entry : entries) {
                if (entry.id().equals(id)) {
                    entry.setWeight(weight);
                    break;
                }
            }
            recalculate();
        }

        public void recalculate() {
            totalWeight = entries.stream().mapToDouble(LootEntry::weight).sum();
        }

        public List<LootEntry> entries() {
            return entries;
        }

        public LootEntry random() {
            if (entries.isEmpty() || totalWeight <= 0) {
                return null;
            }
            double roll = ThreadLocalRandom.current().nextDouble() * totalWeight;
            double current = 0;
            for (LootEntry entry : entries) {
                current += entry.weight();
                if (roll < current) {
                    return entry;
                }
            }
            return entries.get(entries.size() - 1);
        }

        public List<ItemStack> roll(int amount) {
            List<ItemStack> result = new ArrayList<>();
            for (int i = 0; i < amount; i++) {
                LootEntry entry = random();
                if (entry != null) {
                    result.add(entry.stack());
                }
            }
            return result;
        }
    }
}
