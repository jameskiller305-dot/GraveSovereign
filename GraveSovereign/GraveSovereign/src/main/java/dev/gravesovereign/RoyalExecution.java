package dev.gravesovereign;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Ability: slam the sword down and send out a dark green soul wave that pulls enemies in. */
public final class RoyalExecution {

    private static final Particle.DustOptions GREEN = new Particle.DustOptions(Color.fromRGB(26, 170, 62), 1.8f);
    private static final Particle.DustOptions DARK = new Particle.DustOptions(Color.fromRGB(8, 64, 26), 1.4f);
    private static final int WAVE_TICKS = 10;

    private RoyalExecution() {
    }

    public static void cast(GraveSovereignPlugin plugin, Player player, int consumedCharges) {
        FileConfiguration c = plugin.getConfig();
        double radius = c.getDouble("royal-execution.radius", 10.0);
        double range = c.getDouble("royal-execution.range", 4.0);
        double damage = c.getDouble("royal-execution.base-damage", 8.0)
                + consumedCharges * c.getDouble("royal-execution.damage-per-charge", 3.0);
        int witherTicks = c.getInt("royal-execution.wither-seconds", 3) * 20;
        double pull = c.getDouble("royal-execution.pull-strength", 1.0);

        World world = player.getWorld();
        Location impact = findImpact(player, range);

        player.swingMainHand();

        // Slam effects
        world.playSound(impact, Sound.ENTITY_WITHER_BREAK_BLOCK, 1.2f, 0.6f);
        world.playSound(impact, Sound.BLOCK_ANVIL_LAND, 1.0f, 0.5f);
        world.playSound(impact, Sound.ENTITY_WITHER_SHOOT, 0.8f, 0.5f);
        world.spawnParticle(Particle.BLOCK, impact.clone().add(0, 0.2, 0), 60, 1.2, 0.2, 1.2, 0.0,
                Material.SOUL_SOIL.createBlockData());
        world.spawnParticle(Particle.EXPLOSION, impact.clone().add(0, 0.5, 0), 2, 0.4, 0.1, 0.4, 0.0);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, impact.clone().add(0, 0.3, 0), 40, 0.6, 0.3, 0.6, 0.08);

        final Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }
                tick++;
                double r = radius * tick / (double) WAVE_TICKS;
                drawRing(world, impact, r);

                for (LivingEntity target : world.getNearbyLivingEntities(impact, radius, 4.0, radius)) {
                    if (hit.contains(target.getUniqueId()) || !plugin.isEnemy(player, target)) {
                        continue;
                    }
                    double dx = target.getLocation().getX() - impact.getX();
                    double dz = target.getLocation().getZ() - impact.getZ();
                    if (Math.hypot(dx, dz) > r) {
                        continue;
                    }
                    hit.add(target.getUniqueId());
                    plugin.dealDamage(target, damage, player);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, witherTicks, 1));
                    world.spawnParticle(Particle.SCULK_SOUL, target.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.03);
                    pullToward(plugin, target, impact, pull);
                }

                if (tick >= WAVE_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private static Location findImpact(Player player, double range) {
        World world = player.getWorld();
        Vector dir = player.getEyeLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-4) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize().multiply(range);
        Location ahead = player.getLocation().add(dir);

        RayTraceResult ray = world.rayTraceBlocks(ahead.clone().add(0, 3, 0), new Vector(0, -1, 0), 8.0,
                FluidCollisionMode.NEVER, true);
        if (ray != null) {
            return ray.getHitPosition().toLocation(world);
        }
        return ahead;
    }

    private static void drawRing(World world, Location center, double r) {
        int points = (int) (r * 8) + 16;
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            double x = center.getX() + Math.cos(angle) * r;
            double z = center.getZ() + Math.sin(angle) * r;
            Location loc = new Location(world, x, center.getY() + 0.2, z);
            world.spawnParticle(Particle.DUST, loc, 1, 0.05, 0.1, 0.05, 0.0, (i % 2 == 0) ? GREEN : DARK);
            if (i % 5 == 0) {
                world.spawnParticle(Particle.SOUL, loc.clone().add(0, 0.3, 0), 1, 0.1, 0.3, 0.1, 0.02);
            }
            if (i % 9 == 0) {
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, loc.clone().add(0, 0.2, 0), 1, 0.1, 0.4, 0.1, 0.02);
            }
        }
    }

    private static void pullToward(GraveSovereignPlugin plugin, LivingEntity target, Location impact, double strength) {
        // Applied next tick so the damage knockback does not override it.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!target.isValid()) {
                return;
            }
            Vector toCenter = impact.toVector().subtract(target.getLocation().toVector());
            toCenter.setY(0);
            double length = toCenter.length();
            Vector velocity;
            if (length < 0.4) {
                velocity = new Vector(0, 0.25, 0);
            } else {
                double speed = Math.min(1.8, (0.45 + length * 0.15) * strength);
                velocity = toCenter.multiply(speed / length);
                velocity.setY(0.3);
            }
            target.setVelocity(velocity);
        });
    }
}
