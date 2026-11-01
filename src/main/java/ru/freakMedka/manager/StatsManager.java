package ru.freakMedka.manager;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import ru.freakMedka.FreakMedka;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StatsManager {

    private final FreakMedka plugin;
    private final File file;
    private YamlConfiguration config;
    private final Map<UUID, PlayerStats> statsMap = new HashMap<>();

    public StatsManager(FreakMedka plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void load() {
        statsMap.clear();
        if (!file.exists()) {
            plugin.saveResource("stats.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = config.getConfigurationSection("players");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    ConfigurationSection sec = root.getConfigurationSection(key);
                    if (sec != null) {
                        String name = sec.getString("name", "Unknown");
                        int barrels = sec.getInt("barrels", 0);
                        int mobs = sec.getInt("mobs", 0);
                        int vases = sec.getInt("vases", 0);
                        statsMap.put(uuid, new PlayerStats(uuid, name, barrels, mobs, vases));
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void save() {
        if (config == null) {
            config = new YamlConfiguration();
        }
        ConfigurationSection root = config.createSection("players");
        for (PlayerStats ps : statsMap.values()) {
            ConfigurationSection sec = root.createSection(ps.uuid.toString());
            sec.set("name", ps.name);
            sec.set("barrels", ps.barrels);
            sec.set("mobs", ps.mobs);
            sec.set("vases", ps.vases);
        }
        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Не удалось сохранить stats.yml: " + e.getMessage());
        }
    }

    private PlayerStats getOrCreate(Player player) {
        PlayerStats ps = statsMap.computeIfAbsent(player.getUniqueId(),
                u -> new PlayerStats(u, player.getName(), 0, 0, 0));
        ps.name = player.getName();
        return ps;
    }

    public void incrementBarrels(Player player) {
        if (player == null) return;
        PlayerStats ps = getOrCreate(player);
        ps.barrels++;
        save();
    }

    public void incrementMobs(Player player) {
        if (player == null) return;
        PlayerStats ps = getOrCreate(player);
        ps.mobs++;
        save();
    }

    public void incrementVases(Player player) {
        if (player == null) return;
        PlayerStats ps = getOrCreate(player);
        ps.vases++;
        save();
    }

    public List<PlayerStats> getTop(int limit) {
        int barrelPts = plugin.getConfig().getInt("top.points.barrel-open", 5);
        int mobPts = plugin.getConfig().getInt("top.points.mob-kill", 2);
        int vasePts = plugin.getConfig().getInt("top.points.vase-break", 1);

        List<PlayerStats> list = new ArrayList<>(statsMap.values());
        list.sort(Comparator.comparingInt((PlayerStats p) -> p.calcScore(barrelPts, mobPts, vasePts)).reversed());

        if (list.size() > limit) {
            return list.subList(0, limit);
        }
        return list;
    }

    public static class PlayerStats {
        public final UUID uuid;
        public String name;
        public int barrels;
        public int mobs;
        public int vases;

        public PlayerStats(UUID uuid, String name, int barrels, int mobs, int vases) {
            this.uuid = uuid;
            this.name = name;
            this.barrels = barrels;
            this.mobs = mobs;
            this.vases = vases;
        }

        public int calcScore(int barrelPts, int mobPts, int vasePts) {
            return barrels * barrelPts + mobs * mobPts + vases * vasePts;
        }
    }
}
