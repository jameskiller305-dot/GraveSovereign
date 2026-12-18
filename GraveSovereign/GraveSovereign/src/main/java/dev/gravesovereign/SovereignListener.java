package dev.gravesovereign;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.UUID;

public final class SovereignListener implements Listener {

    private final GraveSovereignPlugin plugin;

    public SovereignListener(GraveSovereignPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- passive: King's Curse

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onHit(EntityDamageByEntityEvent event) {
        if (plugin.isInternalDamage()) {
            return;
        }
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        DamageCause cause = event.getCause();
        if (cause != DamageCause.ENTITY_ATTACK && cause != DamageCause.ENTITY_SWEEP_ATTACK) {
            return;
        }
        if (!plugin.isSovereign(player.getInventory().getItemInMainHand())) {
            return;
        }
        UUID knightOwner = plugin.knightOwner(victim);
        if (knightOwner != null && knightOwner.equals(player.getUniqueId())) {
            return;
        }

        int witherTicks = plugin.getConfig().getInt("passive.wither-seconds", 2) * 20;
        victim.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, witherTicks, 0));

        if (cause == DamageCause.ENTITY_ATTACK) {
            plugin.registerHit(player);
        }
    }

    // ---------------------------------------------------------------- ability + ultimate

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        Player player = event.getPlayer();
        if (!plugin.isSovereign(player.getInventory().getItemInMainHand())) {
            return;
        }
        if (event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable() && !player.isSneaking()) {
            return;
        }
        if (player.isSneaking()) {
            plugin.castUltimate(player);
        } else {
            plugin.castExecution(player);
        }
    }

    // ---------------------------------------------------------------- knights

    @EventHandler(ignoreCancelled = true)
    public void onKnightTarget(EntityTargetLivingEntityEvent event) {
        UUID owner = plugin.knightOwner(event.getEntity());
        LivingEntity target = event.getTarget();
        if (owner == null || target == null) {
            return;
        }
        if (target.getUniqueId().equals(owner)) {
            event.setCancelled(true);
            return;
        }
        UUID targetOwner = plugin.knightOwner(target);
        if (targetOwner != null && targetOwner.equals(owner)) {
            event.setCancelled(true);
            return;
        }
        Player ownerPlayer = Bukkit.getPlayer(owner);
        if (ownerPlayer != null && !plugin.isEnemy(ownerPlayer, target)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onKnightProtect(EntityDamageByEntityEvent event) {
        UUID victimOwner = plugin.knightOwner(event.getEntity());
        if (victimOwner == null) {
            return;
        }
        Entity damager = event.getDamager();
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }
        if (damager.getUniqueId().equals(victimOwner)) {
            event.setCancelled(true);
            return;
        }
        UUID damagerOwner = plugin.knightOwner(damager);
        if (damagerOwner != null && damagerOwner.equals(victimOwner)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onKnightDeath(EntityDeathEvent event) {
        if (plugin.knightOwner(event.getEntity()) == null) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // ---------------------------------------------------------------- owner lifecycle

    @EventHandler
    public void onOwnerDeath(PlayerDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        plugin.rise().end(id, true);
        plugin.clearSoulState(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.rise().end(id, false);
        plugin.clearSoulState(id);
    }
}
