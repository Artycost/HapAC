package ru.freakMedka.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.util.HoloUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class BarrelManager {

    private final FreakMedka plugin;
    private final List<Location> barrels = new ArrayList<>();
    private final Map<Location, BarrelTimer> activeTimers = new HashMap<>();

    public BarrelManager(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public void load() {
        unload();
        barrels.clear();
        for (Location loc : plugin.data().getBarrels()) {
            if (loc != null) {
                barrels.add(loc);
                if (loc.isWorldLoaded()) {
                    Block block = loc.getBlock();
                    if (block.getType() != Material.BARREL) {
                        block.setType(Material.BARREL, false);
                    }
                    BlockState bs = block.getState(false);
                    if (bs instanceof org.bukkit.block.Container cont && cont.getInventory().isEmpty()) {
                        fillBarrelLoot(block);
                    }
                }
            }
        }
    }

    public void unload() {
        for (BarrelTimer timer : activeTimers.values()) {
            if (timer.task != null) {
                timer.task.cancel();
            }
            if (timer.display != null && timer.display.isValid()) {
                timer.display.remove();
            }
        }
        activeTimers.clear();
    }

    public void removeBlocks() {
        for (Location loc : barrels) {
            if (loc != null && loc.isWorldLoaded()) {
                Block block = loc.getBlock();
                if (block.getType() == Material.BARREL) {
                    BlockState bs = block.getState(false);
                    if (bs instanceof org.bukkit.block.Container container) {
                        container.getInventory().clear();
                    }
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    public void resetAll() {
        unload();
        for (Location loc : barrels) {
            if (loc.isWorldLoaded()) {
                if (loc.getBlock().getType() != Material.BARREL) {
                    loc.getBlock().setType(Material.BARREL, false);
                }
                fillBarrelLoot(loc.getBlock());
            }
        }
    }

    public void onPlacedByPlayer(Location loc) {
        barrels.add(loc.clone());
        save();
        fillBarrelLoot(loc.getBlock());
    }

    public boolean isBarrel(Block block) {
        if (block == null || block.getType() != Material.BARREL) {
            return false;
        }
        Location loc = block.getLocation();
        return barrels.stream().anyMatch(l -> l.equals(loc));
    }

    public void remove(Block block) {
        if (block == null) return;
        Location loc = block.getLocation();
        BarrelTimer timer = activeTimers.remove(loc);
        if (timer != null) {
            if (timer.task != null) timer.task.cancel();
            if (timer.display != null && timer.display.isValid()) timer.display.remove();
        }
        HoloUtil.removeHologramsAt(loc.clone().add(0.5, 1.2, 0.5), plugin.holoKey(), 1.5);
        if (barrels.removeIf(l -> l.equals(loc))) {
            save();
        }
    }

    public void fillBarrelLoot(Block block) {
        if (block == null || block.getType() != Material.BARREL) {
            return;
        }

        LootManager.LootPool pool = plugin.loot().pool("barrel");
        if (pool == null || pool.entries().isEmpty()) {
            pool = plugin.loot().getOrCreatePool("barrel");
        }

        int min = plugin.getConfig().getInt("barrels.loot-count.min", 5);
        int max = plugin.getConfig().getInt("barrels.loot-count.max", 7);
        if (max < min) {
            max = min;
        }
        int count = ThreadLocalRandom.current().nextInt(min, max + 1);
        List<ItemStack> rolled = pool != null ? pool.roll(count) : new ArrayList<>();
        if (rolled.isEmpty()) {
            rolled = new ArrayList<>(List.of(
                    new ItemStack(Material.IRON_INGOT, 4),
                    new ItemStack(Material.GOLD_INGOT, 2),
                    new ItemStack(Material.BREAD, 6),
                    new ItemStack(Material.COPPER_INGOT, 5),
                    new ItemStack(Material.ARROW, 8)
            ));
        }

        List<Integer> slots = new ArrayList<>();
        int invSize = 27;
        for (int i = 0; i < invSize; i++) {
            slots.add(i);
        }
        Collections.shuffle(slots, ThreadLocalRandom.current());

        Map<Integer, ItemStack> placed = new HashMap<>();
        for (int i = 0; i < Math.min(rolled.size(), slots.size()); i++) {
            placed.put(slots.get(i), rolled.get(i).clone());
        }

        BlockState liveState = block.getState(false);
        if (liveState instanceof org.bukkit.block.Container container) {
            Inventory inv = container.getInventory();
            inv.clear();
            placed.forEach(inv::setItem);
        }

        BlockState snapshot = block.getState();
        if (snapshot instanceof org.bukkit.block.Container container) {
            Inventory inv = container.getInventory();
            inv.clear();
            placed.forEach(inv::setItem);
            snapshot.update(true, false);
        }
    }

    public void onBarrelOpened(Player player, Block block) {
        Location loc = block.getLocation();

        // Если в бочке пусто — сразу наполняем лутом
        BlockState bs = block.getState(false);
        if (bs instanceof org.bukkit.block.Container cont && cont.getInventory().isEmpty()) {
            fillBarrelLoot(block);
        }

        // Если таймер уже идет — не сбрасываем его и не спавним новую голограмму
        if (activeTimers.containsKey(loc)) {
            return;
        }

        if (player != null) {
            plugin.stats().incrementBarrels(player);
        }

        int cooldown = plugin.getConfig().getInt("barrels.cooldown-seconds", 300);
        String format = plugin.getConfig().getString("barrels.hologram-format", "&c{time}");
        double yOffset = plugin.getConfig().getDouble("barrels.hologram-y-offset", 1.2);

        Location holoLoc = loc.clone().add(0.5, yOffset, 0.5);
        Component initialText = HoloUtil.createHoloText(format, cooldown);
        TextDisplay display = HoloUtil.spawnHologram(holoLoc, initialText, plugin.holoKey());
        if (display == null) {
            return;
        }

        BarrelTimer timer = new BarrelTimer(display, cooldown);
        timer.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            timer.remaining--;
            if (timer.remaining <= 0) {
                timer.task.cancel();
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.remove();
                }
                activeTimers.remove(loc);
                fillBarrelLoot(block);
            } else {
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.text(HoloUtil.createHoloText(format, timer.remaining));
                }
            }
        }, 20L, 20L);

        activeTimers.put(loc, timer);
    }

    private void save() {
        plugin.data().getBarrels().clear();
        plugin.data().getBarrels().addAll(barrels);
        plugin.data().save();
    }

    private static class BarrelTimer {
        private final TextDisplay display;
        private int remaining;
        private BukkitTask task;

        public BarrelTimer(TextDisplay display, int remaining) {
            this.display = display;
            this.remaining = remaining;
        }
    }
}
