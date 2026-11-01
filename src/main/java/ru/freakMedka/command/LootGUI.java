package ru.freakMedka.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.manager.LootManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class LootGUI implements Listener {

    private final FreakMedka plugin;
    private final Map<UUID, String> openPools = new HashMap<>();

    public LootGUI(FreakMedka plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void open(Player player, String poolName) {
        String normalized = plugin.loot().normalizePoolName(poolName);
        LootManager.LootPool pool = plugin.loot().getOrCreatePool(normalized);

        Inventory inv = Bukkit.createInventory(null, 54,
                Component.text("Настройка лута: " + normalized, NamedTextColor.DARK_AQUA));

        renderPool(inv, pool);

        player.openInventory(inv);
        openPools.put(player.getUniqueId(), normalized);
    }

    private void renderPool(Inventory inv, LootManager.LootPool pool) {
        inv.clear();
        int slot = 0;
        for (LootManager.LootEntry entry : pool.entries()) {
            if (slot >= 54) {
                break;
            }
            ItemStack display = entry.stack().clone();
            double percent = percent(pool, entry);

            List<Component> lore = new ArrayList<>();
            if (display.hasItemMeta() && display.getItemMeta().hasLore()) {
                List<Component> originalLore = display.getItemMeta().lore();
                if (originalLore != null) {
                    lore.addAll(originalLore);
                    lore.add(Component.empty());
                }
            }
            lore.add(Component.text("Шанс: " + String.format(Locale.US, "%.1f", percent) + "%", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Вес: " + (long) entry.weight(), NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("────────────────────────", NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("ЛКМ: ", NamedTextColor.GREEN)
                    .append(Component.text("+1 к весу", NamedTextColor.WHITE))
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("ПКМ: ", NamedTextColor.RED)
                    .append(Component.text("-1 к весу", NamedTextColor.WHITE))
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Shift+ЛКМ: ", NamedTextColor.GOLD)
                    .append(Component.text("+10 к весу", NamedTextColor.WHITE))
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Shift+ПКМ / Q: ", NamedTextColor.DARK_RED)
                    .append(Component.text("Удалить предмет", NamedTextColor.RED))
                    .decoration(TextDecoration.ITALIC, false));

            display.editMeta(meta -> meta.lore(lore));
            inv.setItem(slot++, display);
        }
    }

    private double percent(LootManager.LootPool pool, LootManager.LootEntry entry) {
        double total = pool.entries().stream().mapToDouble(LootManager.LootEntry::weight).sum();
        if (total <= 0) {
            return 0;
        }
        return entry.weight() / total * 100.0;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String poolName = openPools.get(player.getUniqueId());
        if (poolName == null) {
            return;
        }

        Inventory top = event.getView().getTopInventory();
        Inventory clickedInv = event.getClickedInventory();
        if (clickedInv == null) {
            return;
        }

        event.setCancelled(true);

        LootManager.LootPool pool = plugin.loot().getOrCreatePool(poolName);

        // 1. Клик по нижнему инвентарю (инвентарь игрока) -> ДОБАВЛЕНИЕ ПРЕДМЕТА
        if (clickedInv == event.getView().getBottomInventory()) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) {
                return;
            }

            if (pool.entries().size() >= 54) {
                player.sendMessage(Component.text("Меню лута заполнено (максимум 54 предмета)!", NamedTextColor.RED));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                return;
            }

            // Добавляем копию предмета в пул лута
            ItemStack toAdd = clicked.clone();
            String id = "item_" + System.currentTimeMillis() + "_" + pool.entries().size();
            pool.add(new LootManager.LootEntry(id, toAdd, 10.0));
            plugin.loot().savePool(poolName);

            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
            renderPool(top, pool);
            return;
        }

        // 2. Клик по верхнему инвентарю (сундуку с лутом) -> НАСТРОЙКА ШАНСОВ И УДАЛЕНИЕ
        if (clickedInv == top) {
            int slot = event.getSlot();
            if (slot < 0 || slot >= pool.entries().size()) {
                return;
            }

            LootManager.LootEntry entry = pool.entries().get(slot);
            ClickType click = event.getClick();

            // Удаление предмета: Shift+ПКМ, клавиша Q (Drop), клик колесиком
            if ((event.isShiftClick() && event.isRightClick())
                    || click == ClickType.DROP || click == ClickType.CONTROL_DROP
                    || click == ClickType.MIDDLE) {
                pool.remove(entry.id());
                plugin.loot().savePool(poolName);
                player.playSound(player.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.6f, 1.5f);
                renderPool(top, pool);
                return;
            }

            // Увеличение веса на +10 (Shift + ЛКМ)
            if (event.isShiftClick() && event.isLeftClick()) {
                pool.setWeight(entry.id(), entry.weight() + 10);
                plugin.loot().savePool(poolName);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.4f);
                renderPool(top, pool);
                return;
            }

            // Увеличение веса на +1 (ЛКМ)
            if (event.isLeftClick()) {
                pool.setWeight(entry.id(), entry.weight() + 1);
                plugin.loot().savePool(poolName);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                renderPool(top, pool);
                return;
            }

            // Уменьшение веса на -1 (ПКМ)
            if (event.isRightClick()) {
                double newWeight = entry.weight() - 1;
                if (newWeight <= 0) {
                    pool.remove(entry.id());
                    player.playSound(player.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.6f, 1.5f);
                } else {
                    pool.setWeight(entry.id(), newWeight);
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.9f);
                }
                plugin.loot().savePool(poolName);
                renderPool(top, pool);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (openPools.containsKey(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        String poolName = openPools.remove(player.getUniqueId());
        if (poolName == null) {
            return;
        }
        plugin.loot().savePool(poolName);
        player.sendMessage(Component.text("[FreakMedka] Лут '" + poolName + "' сохранён.", NamedTextColor.GREEN));
    }
}
