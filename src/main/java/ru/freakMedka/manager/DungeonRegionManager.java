package ru.freakMedka.manager;

import org.bukkit.entity.Player;
import ru.freakMedka.FreakMedka;

/**
 * Утилита для проверки прав и тегов игроков в данже.
 * (пока используется как точка расширения, не трогай)
 */
public class DungeonRegionManager {

    private final FreakMedka plugin;

    public DungeonRegionManager(FreakMedka plugin) {
        this.plugin = plugin;
    }

    public void load() {
        // зарезервировано
    }

    public boolean inDungeon(Player player) {
        return plugin.schematics().inRegion(player.getLocation());
    }
}
