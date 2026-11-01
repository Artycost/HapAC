package ru.freakMedka.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;

public final class HoloUtil {

    private HoloUtil() {}

    public static String formatTime(long totalSeconds) {
        if (totalSeconds < 0) {
            totalSeconds = 0;
        }
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    public static Component createHoloText(String format, long remainingSeconds) {
        if (format == null || format.isBlank()) {
            format = "&c{time}";
        }
        String text = format.replace("{time}", formatTime(remainingSeconds));
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    /**
     * Удаляет любые висящие голограммы вокруг указанной точки.
     */
    public static void removeHologramsAt(Location loc, NamespacedKey holoKey, double radius) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        for (Entity entity : world.getNearbyEntities(loc, radius, radius, radius)) {
            if (entity instanceof TextDisplay td) {
                boolean isOurs = (holoKey != null && td.getPersistentDataContainer().has(holoKey, PersistentDataType.STRING))
                        || td.getScoreboardTags().contains("medka_holo");
                if (isOurs) {
                    td.remove();
                    continue;
                }
                if (loc.distanceSquared(td.getLocation()) <= 0.8 * 0.8) {
                    Component text = td.text();
                    String plain = text != null ? LegacyComponentSerializer.legacyAmpersand().serialize(text) : "";
                    if (plain.matches(".*\\d{1,2}:\\d{2}.*")) {
                        td.remove();
                    }
                }
            }
        }
    }

    /**
     * Спавнит новую голограмму, гарантируя отсутствие наложений и дубликатов.
     */
    public static TextDisplay spawnHologram(Location loc, Component initialText, NamespacedKey holoKey) {
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }

        // Гарантированно удаляем любые старые/зависшие голограммы в этой точке
        removeHologramsAt(loc, holoKey, 1.5);

        return world.spawn(loc, TextDisplay.class, holo -> {
            holo.setBillboard(Display.Billboard.CENTER);
            holo.setSeeThrough(false); // Включаем нормальную проверку глубины (без наслоений)
            holo.setShadowed(true);    // Четкая красивая тень
            holo.setPersistent(false); // Не сохранять в файл чанка на диск
            holo.setBackgroundColor(Color.fromARGB(0, 0, 0, 0)); // Прозрачный фон
            holo.addScoreboardTag("medka_holo");
            holo.getPersistentDataContainer().set(holoKey, PersistentDataType.STRING, "medka_holo");
            holo.text(initialText);
        });
    }

    public static void removeAllHolograms(NamespacedKey holoKey) {
        if (holoKey == null) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntitiesByClass(TextDisplay.class)) {
                if (entity.getPersistentDataContainer().has(holoKey, PersistentDataType.STRING)
                        || entity.getScoreboardTags().contains("medka_holo")) {
                    entity.remove();
                }
            }
        }
    }
}
