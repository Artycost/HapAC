package ru.freakMedka.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import ru.freakMedka.FreakMedka;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Схематика медного данжа: приват и автовосстановление зоны.
 */
public class SchematicManager {

    private final FreakMedka plugin;
    private final List<Region> regions = new ArrayList<>();

    public SchematicManager(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public void load() {
        regions.clear();
        regions.addAll(plugin.data().getSchematics());
    }

    public void unload() {
        // Регионы остаются в конфиге
    }

    public boolean add(Location first, Location second) {
        if (first == null || second == null || first.getWorld() == null || second.getWorld() == null) {
            return false;
        }
        if (!first.getWorld().getName().equalsIgnoreCase(second.getWorld().getName())) {
            return false;
        }
        Region region = new Region(first, second);
        regions.add(region);
        save();
        return true;
    }

    public void clearRegions() {
        regions.clear();
        plugin.data().getSchematics().clear();
        plugin.data().save();
    }

    public List<Region> getRegions() {
        return regions;
    }

    public boolean inRegion(Location loc) {
        if (loc == null) {
            return false;
        }
        for (Region region : regions) {
            if (region.contains(loc)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Блок в схематике сломан: отменяем дроп и восстанавливаем его через время.
     */
    public void onBreak(Block block) {
        Location loc = block.getLocation();
        BlockData data = block.getBlockData().clone();
        long delay = restoreDelayTicks();

        block.setType(Material.AIR, false);

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (loc.getBlock().getType() == Material.AIR) {
                loc.getBlock().setBlockData(data, false);
            }
        }, delay);
    }

    /**
     * Игрок поставил блок в схематике: убираем его через время.
     */
    public void onPlace(Block block) {
        Location loc = block.getLocation();
        long delay = placeFadeTicks();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Block current = loc.getBlock();
            if (current.getType() != Material.AIR) {
                current.setType(Material.AIR, false);
            }
        }, delay);
    }

    private long restoreDelayTicks() {
        int min = plugin.getConfig().getInt("schematic.restore-min-seconds", 30);
        int max = plugin.getConfig().getInt("schematic.restore-max-seconds", 30);
        int seconds = ThreadLocalRandom.current().nextInt(min, max + 1);
        return seconds * 20L;
    }

    private long placeFadeTicks() {
        int seconds = plugin.getConfig().getInt("schematic.place-fade-seconds", 15);
        return seconds * 20L;
    }

    private void save() {
        plugin.data().getSchematics().clear();
        plugin.data().getSchematics().addAll(regions);
        plugin.data().save();
    }

    public static class Region {
        private final String worldName;
        private final int minX, minY, minZ;
        private final int maxX, maxY, maxZ;

        public Region(Location loc1, Location loc2) {
            this.worldName = loc1.getWorld().getName();
            this.minX = Math.min(loc1.getBlockX(), loc2.getBlockX());
            this.maxX = Math.max(loc1.getBlockX(), loc2.getBlockX());
            this.minY = Math.min(loc1.getBlockY(), loc2.getBlockY());
            this.maxY = Math.max(loc1.getBlockY(), loc2.getBlockY());
            this.minZ = Math.min(loc1.getBlockZ(), loc2.getBlockZ());
            this.maxZ = Math.max(loc1.getBlockZ(), loc2.getBlockZ());
        }

        public Region(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.worldName = worldName;
            this.minX = Math.min(minX, maxX);
            this.maxX = Math.max(minX, maxX);
            this.minY = Math.min(minY, maxY);
            this.maxY = Math.max(minY, maxY);
            this.minZ = Math.min(minZ, maxZ);
            this.maxZ = Math.max(minZ, maxZ);
        }

        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null) {
                return false;
            }
            if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) {
                return false;
            }
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX && x <= maxX
                    && y >= minY && y <= maxY
                    && z >= minZ && z <= maxZ;
        }

        public int getVolume() {
            return getWidthX() * getHeightY() * getLengthZ();
        }

        public int getWidthX() {
            return maxX - minX + 1;
        }

        public int getHeightY() {
            return maxY - minY + 1;
        }

        public int getLengthZ() {
            return maxZ - minZ + 1;
        }

        public String getWorldName() {
            return worldName;
        }

        public int getMinX() {
            return minX;
        }

        public int getMinY() {
            return minY;
        }

        public int getMinZ() {
            return minZ;
        }

        public int getMaxX() {
            return maxX;
        }

        public int getMaxY() {
            return maxY;
        }

        public int getMaxZ() {
            return maxZ;
        }
    }
}
