package ru.freakMedka.listener;

import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import ru.freakMedka.FreakMedka;

public class ChunkListener implements Listener {

    private final FreakMedka plugin;

    public ChunkListener(FreakMedka plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            if (entity instanceof TextDisplay td) {
                if (td.getPersistentDataContainer().has(plugin.holoKey(), PersistentDataType.STRING)
                        || td.getScoreboardTags().contains("medka_holo")) {
                    td.remove();
                }
            }
        }
    }
}
