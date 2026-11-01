package ru.freakMedka.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.TrialSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import ru.freakMedka.FreakMedka;
import ru.freakMedka.util.HoloUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class SpawnerManager {

    private final FreakMedka plugin;
    private final NamespacedKey typeKey;
    private final List<Location> spawners = new ArrayList<>();

    private final Map<Location, EntityType> assignedMobTypes = new HashMap<>();
    private final Map<Location, SpawnerBattle> activeBattles = new HashMap<>();
    private final Map<Location, SpawnerTimer> activeTimers = new HashMap<>();
    private BukkitTask proximityTask;

    public SpawnerManager(FreakMedka plugin) {
        this.plugin = plugin;
        this.typeKey = plugin.typeKey();
    }

    public void load() {
        unload();
        spawners.clear();
        assignedMobTypes.clear();
        for (Location loc : plugin.data().getSpawners()) {
            if (loc != null) {
                spawners.add(loc);
                assignedMobTypes.put(loc, rollMobType());
                if (loc.isWorldLoaded()) {
                    place(loc);
                }
            }
        }
        startProximityTask();
    }

    public void unload() {
        if (proximityTask != null) {
            proximityTask.cancel();
            proximityTask = null;
        }

        // Очищаем активные битвы и их мобов
        for (SpawnerBattle battle : activeBattles.values()) {
            if (battle.waveTask != null) {
                battle.waveTask.cancel();
                battle.waveTask = null;
            }
            for (UUID mobId : battle.aliveMobs) {
                Entity entity = Bukkit.getEntity(mobId);
                if (entity != null && entity.isValid()) {
                    entity.remove();
                }
            }
        }
        activeBattles.clear();

        // Очищаем активные таймеры
        for (SpawnerTimer timer : activeTimers.values()) {
            if (timer.task != null) {
                timer.task.cancel();
            }
            if (timer.display != null && timer.display.isValid()) {
                timer.display.remove();
            }
        }
        activeTimers.clear();
    }

    public void removeBlocks() {
        for (Location loc : spawners) {
            if (loc != null && loc.isWorldLoaded()) {
                Block block = loc.getBlock();
                if (block.getType() == Material.TRIAL_SPAWNER) {
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    public void resetAll() {
        unload();
        for (Location loc : spawners) {
            assignedMobTypes.put(loc, rollMobType());
            if (loc.isWorldLoaded()) {
                place(loc);
            }
        }
        startProximityTask();
    }

    public void add(Location loc) {
        spawners.add(loc.clone());
        assignedMobTypes.put(loc, rollMobType());
        place(loc);
        save();
    }

    public void onPlacedByPlayer(Location loc) {
        spawners.add(loc.clone());
        assignedMobTypes.put(loc, rollMobType());
        save();
        setupBlock(loc);
    }

    public void remove(Block block) {
        if (block == null) return;
        Location loc = block.getLocation();
        assignedMobTypes.remove(loc);
        SpawnerBattle battle = activeBattles.remove(loc);
        if (battle != null) {
            if (battle.waveTask != null) battle.waveTask.cancel();
            for (UUID mobId : battle.aliveMobs) {
                Entity ent = Bukkit.getEntity(mobId);
                if (ent != null && ent.isValid()) ent.remove();
            }
        }
        SpawnerTimer timer = activeTimers.remove(loc);
        if (timer != null) {
            if (timer.task != null) timer.task.cancel();
            if (timer.display != null && timer.display.isValid()) timer.display.remove();
        }
        HoloUtil.removeHologramsAt(loc.clone().add(0.5, 1.2, 0.5), plugin.holoKey(), 1.5);
        if (spawners.removeIf(l -> l.equals(loc))) {
            save();
        }
    }

    public boolean isSpawner(Block block) {
        if (block == null || block.getType() != Material.TRIAL_SPAWNER) {
            return false;
        }
        return spawners.stream().anyMatch(l -> l.equals(block.getLocation()));
    }

    public void place(Location loc) {
        Block block = loc.getBlock();
        block.setType(Material.TRIAL_SPAWNER, false);
        setupBlock(loc);
    }

    private void setupBlock(Location loc) {
        Block block = loc.getBlock();
        if (block.getBlockData() instanceof TrialSpawner data) {
            data.setTrialSpawnerState(TrialSpawner.State.INACTIVE);
            block.setBlockData(data);
        }
        disableVanillaLogic(block);
    }

    private void disableVanillaLogic(Block block) {
        BlockState state = block.getState();
        if (state instanceof org.bukkit.block.TrialSpawner spawner) {
            spawner.setCooldownEnd(Long.MAX_VALUE);
            spawner.setCooldownLength(Integer.MAX_VALUE);
            spawner.setNextSpawnAttempt(Long.MAX_VALUE);
            spawner.update();
        }
    }

    /**
     * Случайный выбор моба для нового раунда: Зомби, Болотник, Пещерный паук, Паук, Скелет.
     */
    public EntityType rollMobType() {
        List<String> types = plugin.getConfig().getStringList("spawners.mob-types");
        List<EntityType> pool = new ArrayList<>();
        if (types != null && !types.isEmpty()) {
            for (String t : types) {
                try {
                    pool.add(EntityType.valueOf(t.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        if (pool.isEmpty()) {
            pool = List.of(
                    EntityType.ZOMBIE,
                    EntityType.BOGGED,
                    EntityType.CAVE_SPIDER,
                    EntityType.SPIDER,
                    EntityType.SKELETON
            );
        }
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /**
     * Запуск испытания: рассадник зажигается и начинает спавнить мобов волнами.
     */
    public void startBattle(Location loc, Player player) {
        Block block = loc.getBlock();
        if (!isSpawner(block)) {
            return;
        }
        if (activeTimers.containsKey(loc) || activeBattles.containsKey(loc)) {
            return;
        }

        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        // Зажигаем рассадник (состояние ACTIVE)
        if (block.getBlockData() instanceof TrialSpawner data) {
            data.setTrialSpawnerState(TrialSpawner.State.ACTIVE);
            block.setBlockData(data);
        }

        // Анимация зажигания: ванильный звук обнаружения и пламя
        world.playSound(loc, Sound.BLOCK_TRIAL_SPAWNER_DETECT_PLAYER, 1.0f, 1.0f);
        world.spawnParticle(Particle.FLAME, loc.clone().add(0.5, 0.5, 0.5), 30, 0.25, 0.25, 0.25, 0.05);
        world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, loc.clone().add(0.5, 0.5, 0.5), 25, 0.25, 0.25, 0.25, 0.02);

        // Всего спавнит от 12 до 20 мобов (настраивается в конфиге)
        int totalMin = getInt("spawners.total-mobs.min", "spawner.total-mobs.min", 12);
        int totalMax = getInt("spawners.total-mobs.max", "spawner.total-mobs.max", 20);
        if (totalMax < totalMin) {
            totalMax = totalMin;
        }
        int totalMobs = ThreadLocalRandom.current().nextInt(totalMin, totalMax + 1);

        EntityType mobType = assignedMobTypes.computeIfAbsent(loc, k -> rollMobType());

        SpawnerBattle battle = new SpawnerBattle(loc, totalMobs, mobType);
        activeBattles.put(loc, battle);

        // Спавним первую волну (от 3 до 4 мобов)
        spawnWave(battle, player);
    }

    /**
     * Спавн волны мобов (в 1 волне от 3 до 4 мобов).
     */
    private void spawnWave(SpawnerBattle battle, Player playerHint) {
        Location spawnerLoc = battle.spawnerLoc;
        World world = spawnerLoc.getWorld();
        if (world == null) {
            return;
        }

        int waveMin = getInt("spawners.mobs-per-wave.min", "spawner.mobs-per-wave.min", 3);
        int waveMax = getInt("spawners.mobs-per-wave.max", "spawner.mobs-per-wave.max", 4);
        if (waveMax < waveMin) {
            waveMax = waveMin;
        }
        int waveCount = ThreadLocalRandom.current().nextInt(waveMin, waveMax + 1);
        int remaining = battle.totalMobsToSpawn - battle.spawnedCount;
        int toSpawn = Math.min(waveCount, remaining);

        Player target = (playerHint != null && playerHint.isOnline()) ? playerHint : findNearestPlayer(spawnerLoc);

        for (int i = 0; i < toSpawn; i++) {
            spawnSingleMob(battle, target);
        }
    }

    private void spawnSingleMob(SpawnerBattle battle, Player target) {
        Location spawnerLoc = battle.spawnerLoc;
        World world = spawnerLoc.getWorld();
        if (world == null) {
            return;
        }

        // Спавним прямо над рассадником
        Location spawnLoc = spawnerLoc.clone().add(0.5, 1.0, 0.5);

        // Анимация спавна: ванильный звук и частицы
        world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION, spawnLoc, 25, 0.25, 0.3, 0.25, 0.02);
        world.spawnParticle(Particle.FLAME, spawnLoc, 15, 0.2, 0.2, 0.2, 0.05);
        world.playSound(spawnLoc, Sound.BLOCK_TRIAL_SPAWNER_SPAWN_MOB, 1.0f, 1.0f);

        EntityType entityType = battle.mobType;
        Class<? extends Mob> mobClass = mobClass(entityType);
        if (mobClass == null) {
            return;
        }

        Mob mob = world.spawn(spawnLoc, mobClass, m -> {
            m.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, "rassadnik");
            m.setRemoveWhenFarAway(false);
            configureMob(m);
        });

        if (mob != null) {
            // Легкий толчок наружу, как в ванильном Tricky Trials
            double vx = ThreadLocalRandom.current().nextDouble(-0.25, 0.25);
            double vz = ThreadLocalRandom.current().nextDouble(-0.25, 0.25);
            mob.setVelocity(new Vector(vx, 0.25, vz));

            battle.aliveMobs.add(mob.getUniqueId());
            battle.spawnedCount++;
            if (target != null && target.isOnline()) {
                mob.setTarget(target);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Class<? extends Mob> mobClass(EntityType entityType) {
        Class<?> clazz = entityType.getEntityClass();
        if (clazz == null || !Mob.class.isAssignableFrom(clazz)) {
            return null;
        }
        return (Class<? extends Mob>) clazz;
    }

    private void configureMob(Mob mob) {
        double health = getDouble("spawners.mob-health", "spawner.mob-health", 20.0);
        double damage = getDouble("spawners.mob-damage", "spawner.mob-damage", 3.0);
        double speed = getDouble("spawners.mob-speed", "spawner.mob-speed", 0.23);

        AttributeInstance hp = mob.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(health);
            mob.setHealth(health);
        }
        AttributeInstance dmg = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (dmg != null) {
            dmg.setBaseValue(damage);
        }
        AttributeInstance spd = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spd != null) {
            spd.setBaseValue(speed);
        }

        // Защита зомби и скелетов от сгорания на солнце
        if (mob instanceof Zombie || mob instanceof AbstractSkeleton) {
            if (mob.getEquipment() != null && mob.getEquipment().getHelmet() == null) {
                ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
                mob.getEquipment().setHelmet(helmet);
                mob.getEquipment().setHelmetDropChance(0.0f);
            }
        }
    }

    /**
     * Обработка смерти моба рассадника.
     */
    public void onMobKilled(LivingEntity entity) {
        UUID mobId = entity.getUniqueId();
        SpawnerBattle found = null;
        for (SpawnerBattle battle : activeBattles.values()) {
            if (battle.aliveMobs.remove(mobId)) {
                found = battle;
                break;
            }
        }

        if (found == null) {
            Location loc = entity.getLocation();
            double bestDist = 25.0 * 25.0;
            for (SpawnerBattle battle : activeBattles.values()) {
                if (battle.spawnerLoc.getWorld().equals(loc.getWorld())) {
                    double dist = battle.spawnerLoc.distanceSquared(loc);
                    if (dist < bestDist) {
                        bestDist = dist;
                        found = battle;
                    }
                }
            }
        }

        if (found != null) {
            checkWaveProgress(found);
        }
    }

    /**
     * Проверка прогресса волны и спавн следующих мобов через 2 секунды.
     */
    private void checkWaveProgress(SpawnerBattle battle) {
        // Очищаем невалидных или мертвых мобов
        battle.aliveMobs.removeIf(uuid -> {
            Entity ent = Bukkit.getEntity(uuid);
            return ent == null || ent.isDead() || !ent.isValid();
        });

        // Если еще есть живые мобы текущей волны — ждем
        if (!battle.aliveMobs.isEmpty()) {
            return;
        }

        // Если следующая волна уже запланирована — не перезапускать и не отменять!
        if (battle.waveTask != null && !battle.waveTask.isCancelled()) {
            return;
        }

        // Все заспавненные мобы волны убиты
        if (battle.spawnedCount >= battle.totalMobsToSpawn) {
            // Все 12-20 мобов заспавнены и убиты! Открываем рассадник и выдаем лут
            finishBattleWithReward(battle);
        } else {
            // Проходит ровно 2 секунды и спавнится следующая волна
            long delayTicks = plugin.getConfig().getLong("spawners.wave-delay-seconds", 2) * 20L;
            battle.waveTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                battle.waveTask = null;
                spawnWave(battle, findNearestPlayer(battle.spawnerLoc));
            }, delayTicks);
        }
    }

    /**
     * Завершение испытания: открытие, выдача наград, закрытие и таймер на 6 минут.
     */
    private void finishBattleWithReward(SpawnerBattle battle) {
        if (battle.finishing) {
            return;
        }
        battle.finishing = true;

        Location loc = battle.spawnerLoc;
        Block block = loc.getBlock();
        World world = loc.getWorld();
        if (world == null) {
            activeBattles.remove(loc);
            return;
        }

        if (battle.waveTask != null) {
            battle.waveTask.cancel();
            battle.waveTask = null;
        }

        // Рассадник открывается
        if (block.getBlockData() instanceof TrialSpawner data) {
            data.setTrialSpawnerState(TrialSpawner.State.WAITING_FOR_REWARD_EJECTION);
            block.setBlockData(data);
        }
        world.playSound(loc, Sound.BLOCK_TRIAL_SPAWNER_OPEN_SHUTTER, 1.0f, 1.0f);

        // Выдаем лут вверх из рассадника
        LootManager.LootPool pool = plugin.loot().pool("rassadnik");
        if (pool != null) {
            int min = getInt("spawners.loot-count.min", "spawner.loot-count.min", 2);
            int max = getInt("spawners.loot-count.max", "spawner.loot-count.max", 4);
            int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
            Location dropLoc = loc.clone().add(0.5, 1.0, 0.5);
            for (ItemStack stack : pool.roll(amount)) {
                world.dropItem(dropLoc, stack);
            }
            world.playSound(dropLoc, Sound.BLOCK_TRIAL_SPAWNER_SPAWN_ITEM, 1.0f, 1.0f);
        }

        // Закрывается через секунду и уходит на таймер (6 мин)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (block.getBlockData() instanceof TrialSpawner closed) {
                closed.setTrialSpawnerState(TrialSpawner.State.COOLDOWN);
                block.setBlockData(closed);
            }
            world.playSound(loc, Sound.BLOCK_TRIAL_SPAWNER_CLOSE_SHUTTER, 1.0f, 1.0f);
            activeBattles.remove(loc);
            startCooldownTimer(loc);
        }, 25L);
    }

    /**
     * Запуск голограммы кулдауна на 6 минут (&c{time}).
     */
    private void startCooldownTimer(Location loc) {
        SpawnerTimer old = activeTimers.remove(loc);
        if (old != null) {
            if (old.task != null) old.task.cancel();
            if (old.display != null && old.display.isValid()) old.display.remove();
        }

        long cooldownSeconds = plugin.getConfig().getLong("spawners.cooldown-seconds",
                plugin.getConfig().getLong("spawner.cooldown-seconds", 360));
        String format = plugin.getConfig().getString("spawners.hologram-format", "&c{time}");
        double yOffset = plugin.getConfig().getDouble("spawners.hologram-y-offset", 1.2);

        Location holoLoc = loc.clone().add(0.5, yOffset, 0.5);
        Component initialText = HoloUtil.createHoloText(format, cooldownSeconds);
        TextDisplay display = HoloUtil.spawnHologram(holoLoc, initialText, plugin.holoKey());

        SpawnerTimer timer = new SpawnerTimer(display, (int) cooldownSeconds);
        timer.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            timer.remaining--;
            if (timer.remaining <= 0) {
                timer.task.cancel();
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.remove();
                }
                activeTimers.remove(loc);
                reset(loc);
            } else {
                if (timer.display != null && timer.display.isValid()) {
                    timer.display.text(HoloUtil.createHoloText(format, timer.remaining));
                }
            }
        }, 20L, 20L);

        activeTimers.put(loc, timer);
    }

    private void reset(Location loc) {
        if (!spawners.contains(loc)) {
            return;
        }
        // Каждое обновление таймера выбирается случайный моб!
        assignedMobTypes.put(loc, rollMobType());

        Block block = loc.getBlock();
        if (block.getBlockData() instanceof TrialSpawner data) {
            data.setTrialSpawnerState(TrialSpawner.State.INACTIVE);
            block.setBlockData(data);
        }
    }

    private Player findNearestPlayer(Location loc) {
        Player nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(loc.getWorld())) {
                double dist = p.getLocation().distanceSquared(loc);
                if (dist < bestDist) {
                    bestDist = dist;
                    nearest = p;
                }
            }
        }
        return nearest;
    }

    private void save() {
        plugin.data().getSpawners().clear();
        plugin.data().getSpawners().addAll(spawners);
        plugin.data().save();
    }

    private void startProximityTask() {
        double radius = getDouble("spawners.trigger-radius", "spawner.trigger-radius", 5.0);
        proximityTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // 1. Проверяем подход игроков к неактивным рассадникам
            for (Player player : Bukkit.getOnlinePlayers()) {
                for (Location loc : spawners) {
                    if (!loc.getWorld().equals(player.getWorld())) {
                        continue;
                    }
                    if (loc.distanceSquared(player.getLocation()) <= radius * radius) {
                        startBattle(loc, player);
                    }
                }
            }

            // 2. Эффект горения и проверка прогресса для активных битв
            for (SpawnerBattle battle : activeBattles.values()) {
                Location loc = battle.spawnerLoc;
                World world = loc.getWorld();
                if (world != null) {
                    world.spawnParticle(Particle.FLAME, loc.clone().add(0.5, 0.6, 0.5), 3, 0.15, 0.15, 0.15, 0.01);
                }
                checkWaveProgress(battle);
            }
        }, 15L, 15L);
    }

    private int getInt(String key1, String key2, int def) {
        if (plugin.getConfig().contains(key1)) return plugin.getConfig().getInt(key1);
        return plugin.getConfig().getInt(key2, def);
    }

    private double getDouble(String key1, String key2, double def) {
        if (plugin.getConfig().contains(key1)) return plugin.getConfig().getDouble(key1);
        return plugin.getConfig().getDouble(key2, def);
    }

    private String getString(String key1, String key2, String def) {
        if (plugin.getConfig().contains(key1)) return plugin.getConfig().getString(key1);
        return plugin.getConfig().getString(key2, def);
    }

    private static class SpawnerBattle {
        private final Location spawnerLoc;
        private final int totalMobsToSpawn;
        private final EntityType mobType;
        private int spawnedCount = 0;
        private final Set<UUID> aliveMobs = new HashSet<>();
        private BukkitTask waveTask;
        private boolean finishing = false;

        public SpawnerBattle(Location spawnerLoc, int totalMobsToSpawn, EntityType mobType) {
            this.spawnerLoc = spawnerLoc;
            this.totalMobsToSpawn = totalMobsToSpawn;
            this.mobType = mobType;
        }
    }

    private static class SpawnerTimer {
        private final TextDisplay display;
        private int remaining;
        private BukkitTask task;

        public SpawnerTimer(TextDisplay display, int remaining) {
            this.display = display;
            this.remaining = remaining;
        }
    }
}
