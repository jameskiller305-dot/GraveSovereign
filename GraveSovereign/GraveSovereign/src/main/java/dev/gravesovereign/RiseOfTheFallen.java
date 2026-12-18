package dev.gravesovereign;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Ultimate: summon undead knights that fight for a while, then detonate into soul energy. */
public final class RiseOfTheFallen {

    private static final Particle.DustOptions GREEN = new Particle.DustOptions(Color.fromRGB(26, 170, 62), 2.0f);
    private static final long TICK_INTERVAL = 5L;

    private final GraveSovereignPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private static final class Session {
        final List<WitherSkeleton> knights = new ArrayList<>();
        int ticksLeft;
        BukkitTask task;
    }

    public RiseOfTheFallen(GraveSovereignPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isActive(UUID owner) {
        return sessions.containsKey(owner);
    }

    public void start(Player owner) {
        FileConfiguration c = plugin.getConfig();
        int count = Math.max(1, c.getInt("rise-of-the-fallen.knights", 4));
        int durationTicks = Math.max(1, c.getInt("rise-of-the-fallen.duration-seconds", 12)) * 20;

        end(owner.getUniqueId(), false);

        World world = owner.getWorld();
        Location base = owner.getLocation();
        Session session = new Session();
        session.ticksLeft = durationTicks;

        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            Location spot = safeSpot(base.clone().add(Math.cos(angle) * 2.5, 0, Math.sin(angle) * 2.5), base);
            session.knights.add(spawnKnight(owner, spot));
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, spot.clone().add(0, 1, 0), 30, 0.3, 0.7, 0.3, 0.06);
            world.spawnParticle(Particle.DUST, spot.clone().add(0, 0.3, 0), 25, 0.5, 0.2, 0.5, 0.0, GREEN);
        }
        world.playSound(base, Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.5f);
        world.playSound(base, Sound.ENTITY_WITHER_SKELETON_AMBIENT, 1.0f, 0.6f);

        UUID id = owner.getUniqueId();
        session.task = new BukkitRunnable() {
            @Override
            public void run() {
                tick(id, session);
            }
        }.runTaskTimer(plugin, TICK_INTERVAL, TICK_INTERVAL);
        sessions.put(id, session);
    }

    private Location safeSpot(Location wanted, Location fallback) {
        Location l = wanted.clone();
        for (int i = 0; i < 3; i++) {
            if (l.getBlock().isPassable() && l.clone().add(0, 1, 0).getBlock().isPassable()) {
                return l;
            }
            l.add(0, 1, 0);
        }
        return fallback.clone();
    }

    private WitherSkeleton spawnKnight(Player owner, Location loc) {
        FileConfiguration c = plugin.getConfig();
        double health = c.getDouble("rise-of-the-fallen.knight-health", 60.0);
        double damage = c.getDouble("rise-of-the-fallen.knight-damage", 9.0);
        double speed = c.getDouble("rise-of-the-fallen.knight-speed", 0.32);

        return loc.getWorld().spawn(loc, WitherSkeleton.class, knight -> {
            knight.setPersistent(false);
            knight.setRemoveWhenFarAway(false);
            knight.setCanPickupItems(false);
            knight.customName(Component.text("Fallen Knight", SovereignItem.GREEN));
            knight.setCustomNameVisible(true);
            knight.getPersistentDataContainer().set(plugin.knightKey(), PersistentDataType.STRING,
                    owner.getUniqueId().toString());

            setBase(knight.getAttribute(Attribute.MAX_HEALTH), health);
            setBase(knight.getAttribute(Attribute.ATTACK_DAMAGE), damage);
            setBase(knight.getAttribute(Attribute.MOVEMENT_SPEED), speed);
            setBase(knight.getAttribute(Attribute.KNOCKBACK_RESISTANCE), 0.5);
            setBase(knight.getAttribute(Attribute.FOLLOW_RANGE), 24.0);
            knight.setHealth(health);

            EntityEquipment eq = knight.getEquipment();
            eq.setHelmet(new ItemStack(Material.NETHERITE_HELMET));
            eq.setChestplate(new ItemStack(Material.NETHERITE_CHESTPLATE));
            eq.setLeggings(new ItemStack(Material.NETHERITE_LEGGINGS));
            eq.setBoots(new ItemStack(Material.NETHERITE_BOOTS));
            eq.setItemInMainHand(new ItemStack(Material.NETHERITE_SWORD));
            eq.setItemInOffHand(new ItemStack(Material.AIR));
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND,
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                eq.setDropChance(slot, 0f);
            }
        });
    }

    private static void setBase(AttributeInstance attribute, double value) {
        if (attribute != null) {
            attribute.setBaseValue(value);
        }
    }

    private void tick(UUID id, Session session) {
        Player owner = Bukkit.getPlayer(id);
        session.knights.removeIf(k -> !k.isValid());

        if (owner == null || !owner.isOnline() || session.knights.isEmpty()) {
            end(id, false);
            return;
        }
        session.ticksLeft -= (int) TICK_INTERVAL;
        if (session.ticksLeft <= 0) {
            end(id, true);
            return;
        }

        for (WitherSkeleton knight : session.knights) {
            retarget(owner, knight);
            Location at = knight.getLocation().add(0, 1, 0);
            knight.getWorld().spawnParticle(Particle.SOUL, at, 2, 0.25, 0.5, 0.25, 0.01);
            knight.getWorld().spawnParticle(Particle.DUST, at, 3, 0.3, 0.6, 0.3, 0.0, GREEN);
        }
    }

    private void retarget(Player owner, WitherSkeleton knight) {
        if (!owner.getWorld().equals(knight.getWorld())) {
            knight.teleport(owner.getLocation());
            return;
        }
        Location here = knight.getLocation();

        LivingEntity current = knight.getTarget();
        if (current != null && plugin.isEnemy(owner, current) && current.getWorld().equals(here.getWorld())
                && current.getLocation().distanceSquared(here) < 24 * 24) {
            return;
        }

        double range = 16.0;
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : here.getWorld().getNearbyLivingEntities(here, range, range / 2, range)) {
            if (!plugin.isEnemy(owner, candidate)) {
                continue;
            }
            double d = candidate.getLocation().distanceSquared(here);
            if (d < bestDistance) {
                bestDistance = d;
                best = candidate;
            }
        }
        if (best != null) {
            knight.setTarget(best);
            return;
        }

        knight.setTarget(null);
        double toOwner = owner.getLocation().distanceSquared(here);
        if (toOwner > 30 * 30) {
            knight.teleport(owner.getLocation());
        } else if (toOwner > 6 * 6) {
            knight.getPathfinder().moveTo(owner.getLocation());
        }
    }

    /** Ends the owner's ultimate. With explode=true the surviving knights detonate. */
    public void end(UUID id, boolean explode) {
        Session session = sessions.remove(id);
        if (session == null) {
            return;
        }
        if (session.task != null) {
            session.task.cancel();
        }
        Player owner = Bukkit.getPlayer(id);
        for (WitherSkeleton knight : session.knights) {
            if (!knight.isValid()) {
                continue;
            }
            if (explode && owner != null) {
                detonate(owner, knight.getLocation());
            }
            knight.remove();
        }
    }

    public void endAll() {
        for (UUID id : new ArrayList<>(sessions.keySet())) {
            end(id, false);
        }
    }

    private void detonate(Player owner, Location at) {
        FileConfiguration c = plugin.getConfig();
        double radius = c.getDouble("rise-of-the-fallen.explosion-radius", 5.0);
        double damage = c.getDouble("rise-of-the-fallen.explosion-damage", 12.0);
        World world = at.getWorld();
        Location center = at.clone().add(0, 1, 0);

        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, center, 70, 1.0, 0.8, 1.0, 0.18);
        world.spawnParticle(Particle.SCULK_SOUL, center, 35, 0.8, 0.8, 0.8, 0.08);
        world.spawnParticle(Particle.DUST, center, 90, 1.5, 1.0, 1.5, 0.0, GREEN);
        world.playSound(center, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.9f, 0.7f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.2f);

        for (LivingEntity target : world.getNearbyLivingEntities(center, radius)) {
            if (plugin.isEnemy(owner, target)) {
                plugin.dealDamage(target, damage, owner);
            }
        }
    }
}
