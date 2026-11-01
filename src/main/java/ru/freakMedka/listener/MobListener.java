package ru.freakMedka.listener;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.item.KeyFactory;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Смерть мобов от рассадников: ключи испытаний (8%) и зловещие ключи (5%)
 * выпадают только с этих мобов.
 */
public class MobListener implements Listener {

    private final FreakMedka plugin;

    public MobListener(FreakMedka plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMobDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        String tag = entity.getPersistentDataContainer().get(plugin.typeKey(), PersistentDataType.STRING);
        if (!"rassadnik".equals(tag)) {
            return;
        }

        // Уведомляем менеджер рассадников о смерти моба
        plugin.spawners().onMobKilled(entity);

        if (entity.getKiller() != null) {
            plugin.stats().incrementMobs(entity.getKiller());
        }

        List<ItemStack> drops = event.getDrops();

        // Обычные ключи испытаний: шанс 8% (0.08)
        double keyChance = plugin.getConfig().contains("spawners.trial-key-chance")
                ? plugin.getConfig().getDouble("spawners.trial-key-chance")
                : plugin.getConfig().getDouble("spawner.trial-key-chance", 0.08);
        if (ThreadLocalRandom.current().nextDouble() < keyChance) {
            drops.add(new KeyFactory(plugin).trialKey());
        }

        // Зловещие ключи испытаний: шанс 5% (0.05)
        double ominousChance = plugin.getConfig().contains("spawners.ominous-key-chance")
                ? plugin.getConfig().getDouble("spawners.ominous-key-chance")
                : plugin.getConfig().getDouble("spawner.ominous-key-chance", 0.05);
        if (ThreadLocalRandom.current().nextDouble() < ominousChance) {
            drops.add(new KeyFactory(plugin).ominousKey());
        }
    }
}
