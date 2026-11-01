package ru.freakMedka.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.manager.SchematicManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Обработка кликов палкой (wand): выделение двух углов и создание приват-зоны данжа.
 */
public class WandListener implements Listener {

    private final FreakMedka plugin;
    private final Map<UUID, Location> firstCorner = new HashMap<>();

    public WandListener(FreakMedka plugin) {
        this.plugin = plugin;
    }

    private boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(
                new org.bukkit.NamespacedKey(plugin, "medka_wand"),
                org.bukkit.persistence.PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(BlockDamageEvent event) {
        if (isWand(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (!isWand(item)) {
            return;
        }
        event.setCancelled(true);

        if (event.getAction() != Action.LEFT_CLICK_BLOCK
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getClickedBlock() == null) {
            return;
        }
        Location loc = event.getClickedBlock().getLocation();
        UUID uuid = player.getUniqueId();

        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            firstCorner.put(uuid, loc);
            player.sendActionBar(Component.text("Первый угол: " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ(), NamedTextColor.GOLD));
            return;
        }

        Location first = firstCorner.get(uuid);
        if (first == null) {
            player.sendActionBar(Component.text("Сначала ЛКМ — первый угол", NamedTextColor.RED));
            return;
        }
        if (!first.getWorld().getName().equalsIgnoreCase(loc.getWorld().getName())) {
            player.sendActionBar(Component.text("Углы в разных мирах!", NamedTextColor.RED));
            return;
        }

        if (plugin.schematics().add(first, loc)) {
            firstCorner.remove(uuid);
            SchematicManager.Region reg = new SchematicManager.Region(first, loc);
            player.sendMessage(Component.text("[FreakMedka] Схематика данжа сохранена! Размеры: "
                    + reg.getWidthX() + "x" + reg.getHeightY() + "x" + reg.getLengthZ()
                    + " (" + reg.getVolume() + " блоков).", NamedTextColor.GREEN));
        }
    }
}
