package ru.freakMedka.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.DecoratedPot;
import org.bukkit.block.DecoratedPot.Side;
import org.bukkit.block.TileState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scheduler.BukkitTask;
import ru.freakMedka.FreakMedka;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Узорчатые вазы: расставляются через /freakmedka give vaza,
 * при разбивании дают лут и респавнятся через время.
 */
public class VaseManager {

    private final FreakMedka plugin;
    private final NamespacedKey typeKey;
    private final List<Location> vases = new ArrayList<>();
    private final List<BukkitTask> tasks = new ArrayList<>();

    public VaseManager(FreakMedka plugin) {
        this.plugin = plugin;
        this.typeKey = plugin.typeKey();
    }

    public void load() {
        vases.clear();
        for (Location loc : plugin.data().getVases()) {
            if (loc != null) {
                vases.add(loc);
                if (loc.isWorldLoaded()) {
                    place(loc);
                }
            }
        }
    }

    public void unload() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
    }

    public void removeBlocks() {
        for (Location loc : vases) {
            if (loc != null && loc.isWorldLoaded()) {
                Block block = loc.getBlock();
                if (block.getType() == Material.DECORATED_POT) {
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    public void respawnAllVases() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        for (Location loc : vases) {
            if (loc.isWorldLoaded()) {
                place(loc);
            }
        }
    }

    public void add(Location loc) {
        vases.add(loc.clone());
        place(loc);
        save();
    }

    /**
     * Игрок сам поставил вазу-предмет: оформляем её и запоминаем точку.
     */
    public void onPlacedByPlayer(Location loc, Block block) {
        vases.add(loc.clone());
        save();
        decorate(block);
    }

    public void remove(Block block) {
        if (vases.removeIf(l -> l.equals(block.getLocation()))) {
            save();
        }
    }

    public boolean isVase(Block block) {
        if (block.getType() != Material.DECORATED_POT) {
            return false;
        }
        return vases.stream().anyMatch(l -> l.equals(block.getLocation()));
    }

    public boolean isVase(Location loc) {
        return vases.stream().anyMatch(l -> l.equals(loc));
    }

    public void place(Location loc) {
        Block block = loc.getBlock();
        block.setType(Material.DECORATED_POT, false);
        decorate(block);
    }

    private void decorate(Block block) {
        BlockState state = block.getState();
        if (state instanceof DecoratedPot pot) {
            Material sherd = sherd();
            pot.setSherd(Side.BACK, sherd);
            pot.setSherd(Side.LEFT, sherd);
            pot.setSherd(Side.RIGHT, sherd);
            pot.setSherd(Side.FRONT, sherd);
            pot.update();
        }
        if (state instanceof TileState tile) {
            PersistentDataContainer pdc = tile.getPersistentDataContainer();
            pdc.set(typeKey, PersistentDataType.STRING, "vaza");
            tile.update();
        }
    }

    private Material sherd() {
        String name = plugin.getConfig().getString("vases.sherd", "BLADE_POTTERY_SHERD");
        try {
            return Material.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Material.BLADE_POTTERY_SHERD;
        }
    }

    /**
     * Вызывается после разбивания вазы: выдаёт лут и ставит таймер респавна.
     */
    public void onBreak(Block block, boolean dropItems) {
        if (!isVase(block)) {
            return;
        }
        Location loc = block.getLocation();
        int delayMin = plugin.getConfig().getInt("vases.respawn.min-seconds", 30);
        int delayMax = plugin.getConfig().getInt("vases.respawn.max-seconds", 50);
        int delay = ThreadLocalRandom.current().nextInt(delayMin, delayMax + 1);

        block.setType(Material.AIR, false);

        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            place(loc);
        }, delay * 20L);
        tasks.add(task);

        if (dropItems) {
            int min = plugin.getConfig().getInt("vases.loot-count.min", 2);
            int max = plugin.getConfig().getInt("vases.loot-count.max", 4);
            dropLoot(loc, min, max);
        }
    }

    private void dropLoot(Location loc, int min, int max) {
        LootManager.LootPool pool = plugin.loot().pool("vazi");
        if (pool == null) {
            return;
        }
        int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
        for (ItemStack stack : pool.roll(amount)) {
            Item item = loc.getWorld().dropItem(loc.clone().add(0.5, 0.5, 0.5), stack);
            item.setPickupDelay(10);
        }
    }

    private void save() {
        plugin.data().getVases().clear();
        plugin.data().getVases().addAll(vases);
        plugin.data().save();
    }
}
