package ru.freakMedka.listener;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.item.KeyFactory;

/**
 * Взаимодействие с хранилищами (открытие ключами) и бочками данжа.
 */
public class InteractListener implements Listener {

    private final FreakMedka plugin;

    public InteractListener(FreakMedka plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            return;
        }

        Player player = event.getPlayer();

        // бочка данжа: открытие обрабатывается в onInventoryOpen, не дублируем тут
        if (clicked.getType() == Material.BARREL && plugin.barrels().isBarrel(clicked)) {
            return;
        }

        // хранилища
        if (clicked.getType() != Material.VAULT) {
            return;
        }

        ItemStack inHand = event.getItem();
        if (inHand == null) {
            return;
        }

        Material type = inHand.getType();
        if (type != Material.TRIAL_KEY && type != Material.OMINOUS_TRIAL_KEY) {
            return;
        }

        if (!plugin.vaults().isVault(clicked)) {
            return;
        }

        if (plugin.vaults().isOnCooldown(clicked)) {
            event.setCancelled(true);
            return;
        }

        boolean ominous = plugin.vaults().isOminous(clicked.getLocation());

        // зловещее хранилище открывается только зловещим ключом
        if (ominous && type != Material.OMINOUS_TRIAL_KEY) {
            event.setCancelled(true);
            return;
        }
        // обычное хранилище открывается обычным ключом
        if (!ominous && type != Material.TRIAL_KEY) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        // забираем один ключ
        inHand.setAmount(inHand.getAmount() - 1);

        plugin.vaults().onOpen(player, clicked, ominous);
    }

    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getInventory().getHolder() instanceof org.bukkit.block.Barrel barrel) {
            if (plugin.barrels().isBarrel(barrel.getBlock())) {
                if (event.getPlayer() instanceof Player player) {
                    plugin.barrels().onBarrelOpened(player, barrel.getBlock());
                }
            }
        }
    }
}
