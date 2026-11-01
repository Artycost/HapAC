package ru.freakMedka.item;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.freakMedka.FreakMedka;

/**
 * Фабрика ключей испытаний и зловещих ключей.
 */
public class KeyFactory {

    private final FreakMedka plugin;

    public KeyFactory(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public ItemStack trialKey() {
        ItemStack stack = new ItemStack(Material.TRIAL_KEY);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Ключ испытаний", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
        });
        return stack;
    }

    public ItemStack ominousKey() {
        ItemStack stack = new ItemStack(Material.OMINOUS_TRIAL_KEY);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Зловещий ключ испытаний", NamedTextColor.DARK_PURPLE)
                    .decoration(TextDecoration.ITALIC, false));
        });
        return stack;
    }

    // ---------- предметы данжа, ставятся как блоки ----------

    public ItemStack vaseItem() {
        ItemStack stack = new ItemStack(Material.DECORATED_POT);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Узорчатая ваза", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(itemKey(), PersistentDataType.STRING, "vaza");
        });
        return stack;
    }

    public ItemStack spawnerItem() {
        ItemStack stack = new ItemStack(Material.TRIAL_SPAWNER);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Рассадник испытаний", NamedTextColor.AQUA)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(itemKey(), PersistentDataType.STRING, "rassadnik");
        });
        return stack;
    }

    public ItemStack barrelItem() {
        ItemStack stack = new ItemStack(Material.BARREL);
        stack.editMeta(meta -> {
            meta.displayName(Component.text("Бочка данжа", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(itemKey(), PersistentDataType.STRING, "barrel");
        });
        return stack;
    }

    public ItemStack vaultItem(boolean ominous) {
        ItemStack stack = new ItemStack(Material.VAULT);
        stack.editMeta(meta -> {
            if (ominous) {
                meta.displayName(Component.text("Зловещее хранилище", NamedTextColor.DARK_PURPLE)
                        .decoration(TextDecoration.ITALIC, false));
            } else {
                meta.displayName(Component.text("Хранилище", NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false));
            }
            meta.getPersistentDataContainer().set(itemKey(), PersistentDataType.STRING,
                    ominous ? "zloehraniliche" : "hraniliche");
        });
        return stack;
    }

    /**
     * Проверяет, является ли предмет одним из предметов данжа.
     * Возвращает тип ("vaza", "rassadnik", "hraniliche", "zloehraniliche") или null.
     */
    public String dungeonItemType(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(itemKey(), PersistentDataType.STRING);
    }

    private NamespacedKey itemKey() {
        return new NamespacedKey(plugin, "medka_item");
    }
}
