package ru.freakMedka.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.ItemStack;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.item.KeyFactory;

/**
 * Полный приват схематики данжа, разбивание ваз и защита блоков.
 */
public class BreakListener implements Listener {

    private final FreakMedka plugin;

    public BreakListener(FreakMedka plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        boolean adminUnlocked = plugin.isUnlocked() && player.hasPermission("freakmedka.admin");

        // Режим onlock on — админы могут ломать и удалять элементы данжа (с зажатым Shift)
        if (adminUnlocked) {
            Block block = event.getBlock();
            boolean isSpecial = plugin.spawners().isSpawner(block)
                    || plugin.vaults().isVault(block)
                    || plugin.barrels().isBarrel(block)
                    || (block.getType() == Material.DECORATED_POT && plugin.vases().isVase(block));

            if (isSpecial && !player.isSneaking()) {
                event.setCancelled(true);
                player.sendMessage(Component.text("[FreakMedka] Чтобы удалить этот элемент данжа в режиме onlock, сломайте его с зажатым Shift!", NamedTextColor.YELLOW));
                return;
            }

            if (plugin.spawners().isSpawner(block)) {
                plugin.spawners().remove(block);
                player.sendMessage(Component.text("[FreakMedka] Рассадник удалён из данжа.", NamedTextColor.RED));
                return;
            }
            if (plugin.vaults().isVault(block)) {
                plugin.vaults().remove(block);
                player.sendMessage(Component.text("[FreakMedka] Хранилище удалено из данжа.", NamedTextColor.RED));
                return;
            }
            if (plugin.barrels().isBarrel(block)) {
                plugin.barrels().remove(block);
                player.sendMessage(Component.text("[FreakMedka] Бочка удалена из данжа.", NamedTextColor.RED));
                return;
            }
            if (block.getType() == Material.DECORATED_POT && plugin.vases().isVase(block)) {
                plugin.vases().remove(block);
                player.sendMessage(Component.text("[FreakMedka] Ваза удалена из данжа.", NamedTextColor.RED));
                return;
            }
            // Блоки схематики ломаются навсегда
            return;
        }

        Block block = event.getBlock();

        // 1. Рассадник испытаний нельзя сломать
        if (plugin.spawners().isSpawner(block)) {
            event.setCancelled(true);
            return;
        }

        // 2. Хранилища нельзя ломать
        if (plugin.vaults().isVault(block)) {
            event.setCancelled(true);
            return;
        }

        // 3. Бочки данжа нельзя ломать
        if (plugin.barrels().isBarrel(block)) {
            event.setCancelled(true);
            return;
        }

        // 4. Вазы разбиваются с выпадением лута и автореспавном
        if (block.getType() == Material.DECORATED_POT && plugin.vases().isVase(block)) {
            event.setDropItems(false);
            plugin.stats().incrementVases(player);
            plugin.vases().onBreak(block, true);
            return;
        }

        // 5. Блоки схематики данжа: дроп отменяется, блок восстанавливается
        if (plugin.schematics().inRegion(block.getLocation())) {
            event.setDropItems(false);
            plugin.schematics().onBreak(block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItemInHand();
        KeyFactory keys = new KeyFactory(plugin);
        String type = keys.dungeonItemType(item);

        if (type != null) {
            Location loc = event.getBlockPlaced().getLocation();
            switch (type) {
                case "vaza" -> {
                    plugin.vases().onPlacedByPlayer(loc, event.getBlockPlaced());
                    player.sendMessage(Component.text("Ваза установлена и будет здесь респавниться.", NamedTextColor.GREEN));
                }
                case "rassadnik" -> {
                    plugin.spawners().onPlacedByPlayer(loc);
                    player.sendMessage(Component.text("Рассадник испытаний установлен.", NamedTextColor.GREEN));
                }
                case "hraniliche" -> {
                    plugin.vaults().onPlacedByPlayer(loc, false);
                    player.sendMessage(Component.text("Хранилище установлено. Открывается ключом испытаний.", NamedTextColor.GREEN));
                }
                case "zloehraniliche" -> {
                    plugin.vaults().onPlacedByPlayer(loc, true);
                    player.sendMessage(Component.text("Зловещее хранилище установлено. Открывается зловещим ключом.", NamedTextColor.GREEN));
                }
                case "barrel", "bochka" -> {
                    plugin.barrels().onPlacedByPlayer(loc);
                    player.sendMessage(Component.text("Бочка установлена и будет обновлять лут по таймеру.", NamedTextColor.GREEN));
                }
            }
            return;
        }

        // Если включен onlock on — админ может ставить постоянные блоки в схематике
        if (plugin.isUnlocked() && player.hasPermission("freakmedka.admin")) {
            return;
        }

        // Внутри схемы поставленные игроком блоки исчезают через время
        if (plugin.schematics().inRegion(event.getBlockPlaced().getLocation())) {
            plugin.schematics().onPlace(event.getBlockPlaced());
        }
    }

    // --- Защита от взрывов (криперы, ТНТ, кровати, визеры) ---

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> isProtected(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> isProtected(b.getLocation()));
    }

    // --- Защита от вёдер (разлив лавы/воды и забор блоков) ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (plugin.isUnlocked() && event.getPlayer().hasPermission("freakmedka.admin")) {
            return;
        }
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        if (isProtected(target.getLocation()) || isProtected(event.getBlockClicked().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (plugin.isUnlocked() && event.getPlayer().hasPermission("freakmedka.admin")) {
            return;
        }
        if (isProtected(event.getBlockClicked().getLocation())) {
            event.setCancelled(true);
        }
    }

    // --- Защита от огня ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (isProtected(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getBlock() != null && isProtected(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    // --- Защита от поршней ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) {
            if (isProtected(b.getLocation()) || isProtected(b.getRelative(event.getDirection()).getLocation())) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) {
            if (isProtected(b.getLocation())) {
                event.setCancelled(true);
                return;
            }
        }
    }

    // --- Защита от мобов (эндермены и др.) ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (isProtected(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    private boolean isProtected(Location loc) {
        if (loc == null) return false;
        return plugin.schematics().inRegion(loc)
                || plugin.spawners().isSpawner(loc.getBlock())
                || plugin.vaults().isVault(loc.getBlock())
                || plugin.barrels().isBarrel(loc.getBlock())
                || plugin.vases().isVase(loc.getBlock());
    }
}
