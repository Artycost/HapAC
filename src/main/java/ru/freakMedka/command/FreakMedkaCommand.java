package ru.freakMedka.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.item.KeyFactory;
import ru.freakMedka.manager.StatsManager;
import ru.freakMedka.util.HoloUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class FreakMedkaCommand implements TabExecutor {

    private final FreakMedka plugin;
    private final LootGUI gui;

    public FreakMedkaCommand(FreakMedka plugin) {
        this.plugin = plugin;
        this.gui = new LootGUI(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Component.text("Использование: /freakmedka <reload|wand|give|lutseetings|top|update>", NamedTextColor.RED));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.data().load();
                plugin.loot().load();
                plugin.schematics().load();
                plugin.vases().load();
                plugin.spawners().load();
                plugin.vaults().load();
                plugin.barrels().load();
                plugin.stats().load();
                sender.sendMessage(Component.text("[FreakMedka] Конфигурация успешно перезагружена!", NamedTextColor.GREEN));
            }
            case "wand" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Только для игроков", NamedTextColor.RED));
                    return true;
                }
                if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
                    plugin.schematics().clearRegions();
                    player.sendMessage(Component.text("[FreakMedka] Все сохранённые регионы схематики очищены!", NamedTextColor.YELLOW));
                    return true;
                }
                giveWand(player);
                player.sendMessage(Component.text("Палка выделения получена. ЛКМ — первый угол, ПКМ — второй. Для сброса: /freakmedka wand clear", NamedTextColor.GREEN));
            }
            case "give" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Только для игроков", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(Component.text("Использование: /freakmedka give <vaza|hraniliche|rassadnik|zloehraniliche|barrel|kluch|zloykluch>", NamedTextColor.RED));
                    return true;
                }
                give(player, args[1].toLowerCase());
            }
            case "lutseetings", "lootsettings" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Только для игроков", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(Component.text("Использование: /freakmedka lutseetings <vazi|rassadnik|hraniliche|zloehraniliche|baarriel>", NamedTextColor.RED));
                    return true;
                }
                String pool = plugin.loot().normalizePoolName(args[1]);
                gui.open(player, pool);
            }
            case "top" -> {
                if (!sender.hasPermission("freakmedka.admin")) {
                    sender.sendMessage(Component.text("У вас нет прав.", NamedTextColor.RED));
                    return true;
                }
                showTop(sender);
            }
            case "update" -> {
                if (!sender.hasPermission("freakmedka.admin")) {
                    sender.sendMessage(Component.text("У вас нет прав.", NamedTextColor.RED));
                    return true;
                }
                // Сброс всех таймеров, голограмм и респавн ваз/сундуков
                plugin.vases().respawnAllVases();
                plugin.vaults().resetAll();
                plugin.barrels().resetAll();
                plugin.spawners().resetAll();
                HoloUtil.removeAllHolograms(plugin.holoKey());
                sender.sendMessage(Component.text("[FreakMedka] Все таймеры сброшены, вазы и сундуки обновлены!", NamedTextColor.GREEN));
            }
            case "onlock", "unlock" -> {
                if (!sender.hasPermission("freakmedka.admin")) {
                    sender.sendMessage(Component.text("У вас нет прав.", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2) {
                    boolean current = plugin.isUnlocked();
                    sender.sendMessage(Component.text("Режим редактирования данжа: " + (current ? "ВКЛЮЧЕН" : "ВЫКЛЮЧЕН") +
                            ". Используйте: /freakmedka onlock <on|off>", current ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
                    return true;
                }
                if (args[1].equalsIgnoreCase("on")) {
                    plugin.setUnlocked(true);
                    sender.sendMessage(Component.text("[FreakMedka] Режим редактирования данжа ВКЛЮЧЕН. Админы могут ломать и удалять любые элементы данжа.", NamedTextColor.GREEN));
                } else if (args[1].equalsIgnoreCase("off")) {
                    plugin.setUnlocked(false);
                    sender.sendMessage(Component.text("[FreakMedka] Режим редактирования данжа ВЫКЛЮЧЕН. Защита блоков данжа активна.", NamedTextColor.RED));
                } else {
                    sender.sendMessage(Component.text("Использование: /freakmedka onlock <on|off>", NamedTextColor.RED));
                }
            }
            case "clearshematik", "clearschematic", "clearshematika", "clearschematika" -> {
                if (!sender.hasPermission("freakmedka.admin")) {
                    sender.sendMessage(Component.text("У вас нет прав.", NamedTextColor.RED));
                    return true;
                }
                plugin.schematics().clearRegions();
                sender.sendMessage(Component.text("[FreakMedka] Все схематики данжа удалены. Теперь вы можете заново выделить зону через /freakmedka wand.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Использование: /freakmedka <reload|wand|give|lutseetings|top|update|onlock|clearshematik>", NamedTextColor.RED));
        }
        return true;
    }

    private void showTop(CommandSender sender) {
        List<StatsManager.PlayerStats> top = plugin.stats().getTop(3);
        if (top.isEmpty()) {
            String empty = plugin.getConfig().getString("top.empty", "&cСтатистика пока пуста.");
            sender.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(empty));
            return;
        }

        String header = plugin.getConfig().getString("top.header", "&6[FreakMedka] &eТоп 3 покорителей данжа:");
        sender.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(header));

        int barrelPts = plugin.getConfig().getInt("top.points.barrel-open", 5);
        int mobPts = plugin.getConfig().getInt("top.points.mob-kill", 2);
        int vasePts = plugin.getConfig().getInt("top.points.vase-break", 1);
        String format = plugin.getConfig().getString("top.format",
                "&e{place}. &f{player} &7— &a{score} очков &7(Бочек: &e{barrels}&7, Мобов: &e{mobs}&7, Ваз: &e{vases}&7)");

        int place = 1;
        for (StatsManager.PlayerStats ps : top) {
            int score = ps.calcScore(barrelPts, mobPts, vasePts);
            String line = format
                    .replace("{place}", String.valueOf(place++))
                    .replace("{player}", ps.name)
                    .replace("{score}", String.valueOf(score))
                    .replace("{barrels}", String.valueOf(ps.barrels))
                    .replace("{mobs}", String.valueOf(ps.mobs))
                    .replace("{vases}", String.valueOf(ps.vases));
            sender.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(line));
        }
    }

    private void giveWand(Player player) {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        wand.editMeta(meta -> {
            meta.displayName(Component.text("Палка данжа", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(
                    new NamespacedKey(plugin, "medka_wand"), PersistentDataType.BYTE, (byte) 1);
        });
        player.getInventory().addItem(wand);
    }

    private void give(Player player, String what) {
        KeyFactory keys = new KeyFactory(plugin);
        switch (what) {
            case "vaza", "vazy", "ваза" -> {
                player.getInventory().addItem(keys.vaseItem());
                player.sendMessage(Component.text("Ваза получена. Поставь её — она будет респавниться на этом месте.", NamedTextColor.GREEN));
            }
            case "rassadnik", "рассадник" -> {
                player.getInventory().addItem(keys.spawnerItem());
                player.sendMessage(Component.text("Рассадник получен. Поставь его — он будет работать на этом месте.", NamedTextColor.GREEN));
            }
            case "hraniliche", "хранилище" -> {
                player.getInventory().addItem(keys.vaultItem(false));
                player.sendMessage(Component.text("Хранилище получено. Открывается ключом испытаний.", NamedTextColor.GREEN));
            }
            case "zloehraniliche", "злоехранилище" -> {
                player.getInventory().addItem(keys.vaultItem(true));
                player.sendMessage(Component.text("Зловещее хранилище получено. Открывается зловещим ключом.", NamedTextColor.GREEN));
            }
            case "barrel", "baarriel", "barriel", "bochka", "бочка" -> {
                player.getInventory().addItem(keys.barrelItem());
                player.sendMessage(Component.text("Бочка получена. Поставь её — в ней будет появляться лут по таймеру.", NamedTextColor.GREEN));
            }
            case "kluch" -> player.getInventory().addItem(keys.trialKey());
            case "zloykluch" -> player.getInventory().addItem(keys.ominousKey());
            default -> player.sendMessage(Component.text("Неизвестный предмет: " + what, NamedTextColor.RED));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("freakmedka.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return partial(args[0], List.of("reload", "wand", "give", "lutseetings", "top", "update", "onlock", "clearshematik"));
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("wand")) {
                return partial(args[1], List.of("clear"));
            }
            if (args[0].equalsIgnoreCase("give")) {
                return partial(args[1], List.of("vaza", "rassadnik", "hraniliche", "zloehraniliche", "barrel", "kluch", "zloykluch"));
            }
            if (args[0].equalsIgnoreCase("lutseetings") || args[0].equalsIgnoreCase("lootsettings")) {
                Set<String> options = new LinkedHashSet<>();
                options.addAll(List.of("vazi", "rassadnik", "hraniliche", "zloehraniliche", "barrel", "baarriel"));
                options.addAll(plugin.loot().getPoolNames());
                return partial(args[1], new ArrayList<>(options));
            }
            if (args[0].equalsIgnoreCase("onlock") || args[0].equalsIgnoreCase("unlock")) {
                return partial(args[1], List.of("on", "off"));
            }
        }
        return Collections.emptyList();
    }

    private List<String> partial(String input, List<String> options) {
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(input.toLowerCase())) {
                out.add(option);
            }
        }
        return out;
    }
}
