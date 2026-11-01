package ru.freakMedka;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import ru.freakMedka.command.FreakMedkaCommand;
import ru.freakMedka.listener.BreakListener;
import ru.freakMedka.listener.ChunkListener;
import ru.freakMedka.listener.InteractListener;
import ru.freakMedka.listener.MobListener;
import ru.freakMedka.listener.WandListener;
import ru.freakMedka.manager.BarrelManager;
import ru.freakMedka.manager.DataManager;
import ru.freakMedka.manager.DungeonRegionManager;
import ru.freakMedka.manager.LootManager;
import ru.freakMedka.manager.SchematicManager;
import ru.freakMedka.manager.SpawnerManager;
import ru.freakMedka.manager.VaseManager;
import ru.freakMedka.manager.VaultManager;
import ru.freakMedka.manager.StatsManager;
import ru.freakMedka.util.HoloUtil;

public final class FreakMedka extends JavaPlugin {

    private static FreakMedka instance;

    private NamespacedKey typeKey;
    private NamespacedKey holoKey;
    private LootManager lootManager;
    private VaseManager vaseManager;
    private SpawnerManager spawnerManager;
    private VaultManager vaultManager;
    private BarrelManager barrelManager;
    private SchematicManager schematicManager;
    private DungeonRegionManager regionManager;
    private StatsManager statsManager;
    private DataManager dataManager;
    private boolean unlocked = false;

    public static FreakMedka get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        typeKey = new NamespacedKey(this, "medka_type");
        holoKey = new NamespacedKey(this, "medka_holo");

        saveDefaultConfig();

        HoloUtil.removeAllHolograms(holoKey);

        dataManager = new DataManager(this);
        dataManager.load();

        lootManager = new LootManager(this);
        lootManager.load();
        regionManager = new DungeonRegionManager(this);
        schematicManager = new SchematicManager(this);
        vaseManager = new VaseManager(this);
        spawnerManager = new SpawnerManager(this);
        vaultManager = new VaultManager(this);
        barrelManager = new BarrelManager(this);
        statsManager = new StatsManager(this);

        regionManager.load();
        schematicManager.load();
        vaseManager.load();
        spawnerManager.load();
        vaultManager.load();
        barrelManager.load();
        statsManager.load();

        Bukkit.getPluginManager().registerEvents(new BreakListener(this), this);
        Bukkit.getPluginManager().registerEvents(new InteractListener(this), this);
        Bukkit.getPluginManager().registerEvents(new MobListener(this), this);
        Bukkit.getPluginManager().registerEvents(new WandListener(this), this);
        Bukkit.getPluginManager().registerEvents(new ChunkListener(this), this);

        var command = getCommand("freakmedka");
        if (command != null) {
            FreakMedkaCommand cmd = new FreakMedkaCommand(this);
            command.setExecutor(cmd);
            command.setTabCompleter(cmd);
        }

        getLogger().info("FreakMedka запущен. Медный данж к работе готов.");
    }

    @Override
    public void onDisable() {
        if (vaseManager != null) {
            vaseManager.removeBlocks();
            vaseManager.unload();
        }
        if (vaultManager != null) {
            vaultManager.removeBlocks();
            vaultManager.unload();
        }
        if (spawnerManager != null) {
            spawnerManager.removeBlocks();
            spawnerManager.unload();
        }
        if (barrelManager != null) {
            barrelManager.removeBlocks();
            barrelManager.unload();
        }
        if (schematicManager != null) {
            schematicManager.unload();
        }
        if (statsManager != null) {
            statsManager.save();
        }
        if (dataManager != null) {
            dataManager.save();
        }

        HoloUtil.removeAllHolograms(holoKey);

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Mob && entity.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING)) {
                    entity.remove();
                }
            }
        }
    }

    public NamespacedKey typeKey() {
        return typeKey;
    }

    public NamespacedKey holoKey() {
        return holoKey;
    }

    public LootManager loot() {
        return lootManager;
    }

    public VaseManager vases() {
        return vaseManager;
    }

    public SpawnerManager spawners() {
        return spawnerManager;
    }

    public VaultManager vaults() {
        return vaultManager;
    }

    public BarrelManager barrels() {
        return barrelManager;
    }

    public StatsManager stats() {
        return statsManager;
    }

    public DataManager data() {
        return dataManager;
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    public void setUnlocked(boolean unlocked) {
        this.unlocked = unlocked;
    }

    public SchematicManager schematics() {
        return schematicManager;
    }

    public DungeonRegionManager regions() {
        return regionManager;
    }
}
