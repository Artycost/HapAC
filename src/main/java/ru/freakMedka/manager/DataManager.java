package ru.freakMedka.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.freakMedka.FreakMedka;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Надежное хранение позиций всех элементов данжа в отдельном файле data.yml.
 * Защищает данные от перезаписи при редактировании и перезагрузке config.yml.
 */
public class DataManager {

    private final FreakMedka plugin;
    private final File file;
    private YamlConfiguration config;

    private final List<Location> spawners = new ArrayList<>();
    private final List<Location> normalVaults = new ArrayList<>();
    private final List<Location> ominousVaults = new ArrayList<>();
    private final List<Location> barrels = new ArrayList<>();
    private final List<Location> vases = new ArrayList<>();
    private final List<SchematicManager.Region> schematics = new ArrayList<>();

    public DataManager(FreakMedka plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    public void load() {
        spawners.clear();
        normalVaults.clear();
        ominousVaults.clear();
        barrels.clear();
        vases.clear();
        schematics.clear();

        if (!file.exists()) {
            if (plugin.getResource("data.yml") != null) {
                plugin.saveResource("data.yml", false);
            }
        }

        if (file.exists()) {
            config = YamlConfiguration.loadConfiguration(file);

            loadLocations(config.getConfigurationSection("spawners"), spawners);
            loadLocations(config.getConfigurationSection("vaults.normal"), normalVaults);
            loadLocations(config.getConfigurationSection("vaults.ominous"), ominousVaults);
            loadLocations(config.getConfigurationSection("barrels"), barrels);
            loadLocations(config.getConfigurationSection("vases"), vases);
            loadSchematics(config.getConfigurationSection("schematics"));
        }

        // Если в data.yml списки оказались пустыми — подтягиваем из встроенного ресурса или config.yml
        if (spawners.isEmpty() && normalVaults.isEmpty() && barrels.isEmpty() && vases.isEmpty()) {
            java.io.InputStream defStream = plugin.getResource("data.yml");
            if (defStream != null) {
                YamlConfiguration defConfig = YamlConfiguration.loadConfiguration(
                        new java.io.InputStreamReader(defStream, java.nio.charset.StandardCharsets.UTF_8));
                loadLocations(defConfig.getConfigurationSection("spawners"), spawners);
                loadLocations(defConfig.getConfigurationSection("vaults.normal"), normalVaults);
                loadLocations(defConfig.getConfigurationSection("vaults.ominous"), ominousVaults);
                loadLocations(defConfig.getConfigurationSection("barrels"), barrels);
                loadLocations(defConfig.getConfigurationSection("vases"), vases);
                loadSchematics(defConfig.getConfigurationSection("schematics"));
            }
            migrateFromConfig();
            save();
        }
    }

    private void migrateFromConfig() {
        ConfigurationSection root = plugin.getConfig();

        // 1. Spawners
        ConfigurationSection sp = root.getConfigurationSection("spawners.positions");
        if (sp != null) {
            for (String k : sp.getKeys(false)) {
                Location loc = sp.getLocation(k);
                if (loc != null && !containsLoc(spawners, loc)) spawners.add(loc);
            }
        }

        // 2. Vaults
        ConfigurationSection vn = root.getConfigurationSection("vaults.positions");
        if (vn != null) {
            for (String k : vn.getKeys(false)) {
                Location loc = vn.getLocation(k);
                if (loc != null && !containsLoc(normalVaults, loc)) normalVaults.add(loc);
            }
        }
        ConfigurationSection vo = root.getConfigurationSection("vaults.ominous-positions");
        if (vo != null) {
            for (String k : vo.getKeys(false)) {
                Location loc = vo.getLocation(k);
                if (loc != null && !containsLoc(ominousVaults, loc)) ominousVaults.add(loc);
            }
        }

        // 3. Barrels
        ConfigurationSection br = root.getConfigurationSection("barrels.positions");
        if (br != null) {
            for (String k : br.getKeys(false)) {
                Location loc = br.getLocation(k);
                if (loc != null && !containsLoc(barrels, loc)) barrels.add(loc);
            }
        }

        // 4. Vases
        ConfigurationSection vs = root.getConfigurationSection("vases.positions");
        if (vs != null) {
            for (String k : vs.getKeys(false)) {
                Location loc = vs.getLocation(k);
                if (loc != null && !containsLoc(vases, loc)) vases.add(loc);
            }
        }

        // 5. Schematics
        ConfigurationSection sc = root.getConfigurationSection("schematic.regions");
        if (sc != null) {
            for (String k : sc.getKeys(false)) {
                ConfigurationSection sec = sc.getConfigurationSection(k);
                if (sec != null) {
                    if (sec.contains("world") && sec.contains("minX")) {
                        schematics.add(new SchematicManager.Region(
                                sec.getString("world"),
                                sec.getInt("minX"), sec.getInt("minY"), sec.getInt("minZ"),
                                sec.getInt("maxX"), sec.getInt("maxY"), sec.getInt("maxZ")));
                    } else {
                        Location min = sec.getLocation("min");
                        Location max = sec.getLocation("max");
                        if (min != null && max != null) {
                            schematics.add(new SchematicManager.Region(min, max));
                        }
                    }
                }
            }
        }
    }

    private void loadLocations(ConfigurationSection sec, List<Location> target) {
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            if (sec.isConfigurationSection(k)) {
                ConfigurationSection item = sec.getConfigurationSection(k);
                if (item != null) {
                    String worldName = item.getString("world", "world");
                    World world = Bukkit.getWorld(worldName);
                    if (world == null && !Bukkit.getWorlds().isEmpty()) {
                        world = Bukkit.getWorlds().get(0);
                    }
                    if (world != null) {
                        int x = item.getInt("x");
                        int y = item.getInt("y");
                        int z = item.getInt("z");
                        target.add(new Location(world, x, y, z));
                    }
                }
            } else {
                Location loc = sec.getLocation(k);
                if (loc != null) target.add(loc);
            }
        }
    }

    private void loadSchematics(ConfigurationSection sec) {
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            ConfigurationSection item = sec.getConfigurationSection(k);
            if (item != null) {
                String world = item.getString("world", "world");
                int minX = item.getInt("minX");
                int minY = item.getInt("minY");
                int minZ = item.getInt("minZ");
                int maxX = item.getInt("maxX");
                int maxY = item.getInt("maxY");
                int maxZ = item.getInt("maxZ");
                schematics.add(new SchematicManager.Region(world, minX, minY, minZ, maxX, maxY, maxZ));
            }
        }
    }

    public void save() {
        if (config == null) {
            config = new YamlConfiguration();
        }

        saveLocations(config.createSection("spawners"), spawners);
        saveLocations(config.createSection("vaults.normal"), normalVaults);
        saveLocations(config.createSection("vaults.ominous"), ominousVaults);
        saveLocations(config.createSection("barrels"), barrels);
        saveLocations(config.createSection("vases"), vases);
        saveSchematics(config.createSection("schematics"));

        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Не удалось сохранить data.yml: " + e.getMessage());
        }
    }

    private void saveLocations(ConfigurationSection sec, List<Location> list) {
        int i = 0;
        for (Location loc : list) {
            if (loc == null) continue;
            ConfigurationSection item = sec.createSection("p" + i++);
            item.set("world", loc.getWorld() != null ? loc.getWorld().getName() : "world");
            item.set("x", loc.getBlockX());
            item.set("y", loc.getBlockY());
            item.set("z", loc.getBlockZ());
        }
    }

    private void saveSchematics(ConfigurationSection sec) {
        int i = 0;
        for (SchematicManager.Region r : schematics) {
            ConfigurationSection item = sec.createSection("r" + i++);
            item.set("world", r.getWorldName());
            item.set("minX", r.getMinX());
            item.set("minY", r.getMinY());
            item.set("minZ", r.getMinZ());
            item.set("maxX", r.getMaxX());
            item.set("maxY", r.getMaxY());
            item.set("maxZ", r.getMaxZ());
        }
    }

    private boolean containsLoc(List<Location> list, Location loc) {
        return list.stream().anyMatch(l -> l.getBlockX() == loc.getBlockX()
                && l.getBlockY() == loc.getBlockY()
                && l.getBlockZ() == loc.getBlockZ()
                && (l.getWorld() == null || loc.getWorld() == null || l.getWorld().getName().equalsIgnoreCase(loc.getWorld().getName())));
    }

    public List<Location> getSpawners() {
        return spawners;
    }

    public List<Location> getNormalVaults() {
        return normalVaults;
    }

    public List<Location> getOminousVaults() {
        return ominousVaults;
    }

    public List<Location> getBarrels() {
        return barrels;
    }

    public List<Location> getVases() {
        return vases;
    }

    public List<SchematicManager.Region> getSchematics() {
        return schematics;
    }
}
