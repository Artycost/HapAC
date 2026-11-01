package ru.freakMedka.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Vault;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.util.HoloUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class VaultManager {

    private final FreakMedka plugin;
    private final List<Location> normalVaults = new ArrayList<>();
    private final List<Location> ominousVaults = new ArrayList<>();
    private final Map<Location, VaultTimer> activeVaults = new HashMap<>();
    private final java.util.Set<Location> openingVaults = new java.util.HashSet<>();

    public VaultManager(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public void load() {
        unload();
        normalVaults.clear();
        ominousVaults.clear();
        for (Location loc : plugin.data().getNormalVaults()) {
            if (loc != null) {
                normalVaults.add(loc);
                if (loc.isWorldLoaded()) {
                    place(loc, false);
                }
            }
        }
        for (Location loc : plugin.data().getOminousVaults()) {
            if (loc != null) {
                ominousVaults.add(loc);
                if (loc.isWorldLoaded()) {
                    place(loc, true);
                }
            }
        }
    }

    public void unload() {
        for (VaultTimer timer : activeVaults.values()) {
            if (timer.task != null) {
                timer.task.cancel();
            }
            if (timer.display != null && timer.display.isValid()) {
                timer.display.remove();
            }
        }
        activeVaults.clear();
    }

    public void removeBlocks() {
        for (Location loc : normalVaults) {
            if (loc != null && loc.isWorldLoaded()) {
                Block block = loc.getBlock();
                if (block.getType() == Material.VAULT) {
                    block.setType(Material.AIR, false);
                }
            }
        }
        for (Location loc : ominousVaults) {
            if (loc != null && loc.isWorldLoaded()) {
                Block block = loc.getBlock();
                if (block.getType() == Material.VAULT) {
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    public void resetAll() {
        unload();
        for (Location loc : normalVaults) {
            if (loc.isWorldLoaded()) {
                place(loc, false);
            }
        }
        for (Location loc : ominousVaults) {
            if (loc.isWorldLoaded()) {
                place(loc, true);
            }
        }
    }

    public void add(Location loc, boolean ominous) {
        if (ominous) {
            ominousVaults.add(loc.clone());
        } else {
            normalVaults.add(loc.clone());
        }
        save();
        place(loc, ominous);
    }

    public void onPlacedByPlayer(Location loc, boolean ominous) {
        if (ominous) {
            ominousVaults.add(loc.clone());
        } else {
            normalVaults.add(loc.clone());
        }
        save();
        decorate(loc, ominous);
    }

    public void remove(Block block) {
        if (block == null) return;
        Location loc = block.getLocation();
        VaultTimer timer = activeVaults.remove(loc);
        if (timer != null) {
            if (timer.task != null) timer.task.cancel();
            if (timer.display != null && timer.display.isValid()) timer.display.remove();
        }
        HoloUtil.removeHologramsAt(loc.clone().add(0.5, 1.2, 0.5), plugin.holoKey(), 1.5);
        boolean changed = normalVaults.removeIf(l -> l.equals(loc));
        changed |= ominousVaults.removeIf(l -> l.equals(loc));
        if (changed) {
            save();
        }
    }

    public boolean isVault(Block block) {
        if (block == null || block.getType() != Material.VAULT) {
            return false;
        }
        Location loc = block.getLocation();
        return normalVaults.stream().anyMatch(l -> l.equals(loc))
                || ominousVaults.stream().anyMatch(l -> l.equals(loc));
    }

    public boolean isOminous(Location loc) {
        return ominousVaults.stream().anyMatch(l -> l.equals(loc));
    }

    public void place(Location loc, boolean ominous) {
        Block block = loc.getBlock();
        block.setType(Material.VAULT, false);
        decorate(loc, ominous);
    }

    private void decorate(Location loc, boolean ominous) {
        Block block = loc.getBlock();
        if (block.getBlockData() instanceof Vault data) {
            data.setOminous(ominous);
            block.setBlockData(data);
        }
    }

    public void onOpen(Player player, Block block, boolean ominous) {
        Location loc = block.getLocation();
        if (isOnCooldown(block)) {
            return;
        }
        openingVaults.add(loc);

        World world = loc.getWorld();
        if (world == null) {
            openingVaults.remove(loc);
            return;
        }

        if (block.getBlockData() instanceof Vault data) {
            data.setVaultState(Vault.State.EJECTING);
            block.setBlockData(data);
        }

        String poolName = ominous ? "zloehraniliche" : "hraniliche";
        LootManager.LootPool pool = plugin.loot().pool(poolName);
        if (pool != null) {
            int min = plugin.getConfig().getInt("vaults.loot-count.min", 2);
            int max = plugin.getConfig().getInt("vaults.loot-count.max", 4);
            int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
            Location dropLoc = loc.clone().add(0.5, 1, 0.5);
            for (ItemStack stack : pool.roll(amount)) {
                Item item = world.dropItem(dropLoc, stack);
                item.setPickupDelay(20);
            }
        }

        // закрываем и вешаем голограмму-кулдаун
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            openingVaults.remove(loc);
            if (block.getBlockData() instanceof Vault closed) {
                closed.setVaultState(Vault.State.INACTIVE);
                block.setBlockData(closed);
            }
            spawnHologram(loc, ominous);
        }, 40L);
    }

    private void spawnHologram(Location vaultLoc, boolean ominous) {
        // Удаляем старый таймер и дисплей, если существовали
        VaultTimer old = activeVaults.remove(vaultLoc);
        if (old != null) {
            if (old.task != null) old.task.cancel();
            if (old.display != null && old.display.isValid()) old.display.remove();
        }

        long seconds = plugin.getConfig().getLong("vaults.cooldown-seconds",
                plugin.getConfig().getLong("vaults.cooldown-minutes", 8) * 60L);
        String defaultFormat = plugin.getConfig().getString("vaults.hologram-format", "&c{time}");
        String format = ominous
                ? plugin.getConfig().getString("vaults.ominous-hologram-format", defaultFormat)
                : defaultFormat;
        double yOffset = plugin.getConfig().getDouble("vaults.hologram-y-offset", 1.2);

        Location holoLoc = vaultLoc.clone().add(0.5, yOffset, 0.5);
        Component initialText = HoloUtil.createHoloText(format, seconds);
        TextDisplay display = HoloUtil.spawnHologram(holoLoc, initialText, plugin.holoKey());
        if (display == null) {
            return;
        }

        VaultTimer timer = new VaultTimer(display, (int) seconds);
        timer.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            timer.remaining--;
            if (timer.remaining <= 0) {
                timer.task.cancel();
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.remove();
                }
                activeVaults.remove(vaultLoc);
            } else {
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.text(HoloUtil.createHoloText(format, timer.remaining));
                }
            }
        }, 20L, 20L);

        activeVaults.put(vaultLoc, timer);
    }

    public boolean isOnCooldown(Block block) {
        Location loc = block.getLocation();
        return activeVaults.containsKey(loc) || openingVaults.contains(loc);
    }

    private void save() {
        plugin.data().getNormalVaults().clear();
        plugin.data().getNormalVaults().addAll(normalVaults);
        plugin.data().getOminousVaults().clear();
        plugin.data().getOminousVaults().addAll(ominousVaults);
        plugin.data().save();
    }

    private static class VaultTimer {
        private final TextDisplay display;
        private int remaining;
        private BukkitTask task;

        public VaultTimer(TextDisplay display, int remaining) {
            this.display = display;
            this.remaining = remaining;
        }
    }
}
