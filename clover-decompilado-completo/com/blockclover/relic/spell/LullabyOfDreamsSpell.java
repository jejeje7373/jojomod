package com.blockclover.relic.spell;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ControlLockPayload;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterThrows;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.stats.EnemyProfile;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class LullabyOfDreamsSpell implements RelicSpell {
   public static final String MOVE = "scroll_lullaby_of_dreams";
   public static final Identifier BOSS_SLOW_ID = BlockClover.id("lullaby_boss_slow");
   private static final String DATA_PATH = "/data/blockclover/relic/scrolls/scroll_lullaby_of_dreams.json";
   private static final int RELEASE_AGE = 20;
   private static final double SLEEP_DRIFT = 0.5;
   @Nullable
   private static volatile LullabyOfDreamsRules.Params cachedParams;
   private static boolean registered;
   private static final Map<UUID, LullabyOfDreamsSpell.LiveCast> CASTS = new HashMap<>();
   private static final Map<UUID, LullabyOfDreamsSpell.SleepHold> SLEEPING = new HashMap<>();
   private static final Map<UUID, LullabyOfDreamsSpell.BossSlowHold> BOSS_SLOWS = new HashMap<>();
   private static int qaWokeByDamage;

   public static LullabyOfDreamsRules.Params params() {
      LullabyOfDreamsRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = loadParams();
      }

      return p;
   }

   private static LullabyOfDreamsRules.Params loadParams() {
      try {
         LullabyOfDreamsRules.Params var2;
         try (InputStream in = LullabyOfDreamsSpell.class.getResourceAsStream("/data/blockclover/relic/scrolls/scroll_lullaby_of_dreams.json")) {
            if (in == null) {
               throw new IllegalStateException("missing /data/blockclover/relic/scrolls/scroll_lullaby_of_dreams.json");
            }

            JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var2 = (LullabyOfDreamsRules.Params)LullabyOfDreamsRules.Params.CODEC
               .parse(JsonOps.INSTANCE, root.getAsJsonObject("spell"))
               .getOrThrow(ex -> new IllegalStateException("/data/blockclover/relic/scrolls/scroll_lullaby_of_dreams.json spell: " + ex));
         }

         return var2;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public static double mcYawToRulesYaw(float mcYaw) {
      return LullabyOfDreamsRules.wrapDeg(mcYaw + 180.0);
   }

   public static float rulesYawToMcYaw(double rulesYaw) {
      return (float)LullabyOfDreamsRules.wrapDeg(rulesYaw - 180.0);
   }

   @Override
   public String moveId() {
      return "scroll_lullaby_of_dreams";
   }

   @Override
   public void onRegister() {
      register();
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropIds(ids);
   }

   @Override
   public boolean blocksRelicCast(ServerPlayer player) {
      return isSleeping(player);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!SLEEPING.isEmpty() || !BOSS_SLOWS.isEmpty()) {
               tickHolds();
            }
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LullabyOfDreamsSpell::onIncomingAttackWhileAsleep);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LullabyOfDreamsSpell::onDamagePost);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide()) {
               dropIds(List.of(e.getEntity().getUUID()));
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   public static boolean isSleeping(LivingEntity entity) {
      LullabyOfDreamsSpell.SleepHold hold = SLEEPING.get(entity.getUUID());
      return hold != null && hold.level == entity.level() && entity.level().getGameTime() < hold.until;
   }

   public static boolean hasBossSlow(LivingEntity entity) {
      LullabyOfDreamsSpell.BossSlowHold hold = BOSS_SLOWS.get(entity.getUUID());
      return hold != null && hold.level == entity.level() && entity.level().getGameTime() < hold.until;
   }

   @Override
   public void start(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         CASTS.put(caster.getUUID(), new LullabyOfDreamsSpell.LiveCast(caster, level, cast.start()));
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         LullabyOfDreamsSpell.LiveCast live = CASTS.get(caster.getUUID());
         if (live == null || live.castStart != cast.start()) {
            live = new LullabyOfDreamsSpell.LiveCast(caster, level, cast.start());
            CASTS.put(caster.getUUID(), live);
         }

         live.released = true;
         live.releaseTick = level.getGameTime();
         double[] origin = posOf(caster);
         double yaw = mcYawToRulesYaw(targetMcYaw(cast));
         live.rulesCast = new LullabyOfDreamsRules.Cast(caster.getUUID().toString(), origin, yaw);
         if (live.warnStartTick < 0L) {
            live.warnStartTick = live.releaseTick;
         }
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      LullabyOfDreamsSpell.LiveCast live = CASTS.get(caster.getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (caster.level() instanceof ServerLevel level && level == live.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())
            )
          {
            LullabyOfDreamsRules.Params p = params();
            long now = level.getGameTime();
            if (!live.released) {
               int leadAge = age - 20;
               double yaw = mcYawToRulesYaw(targetMcYaw(cast));
               LullabyOfDreamsRules.ConeWarning w = LullabyOfDreamsRules.warning(p, leadAge, posOf(caster), yaw);
               if (w != null) {
                  if (live.warnStartTick < 0L) {
                     live.warnStartTick = now;
                  }

                  int totalWarn = p.warnLeadTicks() + p.channelTicks();
                  Tells.follow(
                     caster,
                     TellShape.cone(caster.position(), rulesYawToMcYaw(w.yawDeg()), w.reach(), w.halfAngleDeg()),
                     live.warnStartTick,
                     totalWarn,
                     live.warnStartTick + totalWarn
                  );
               }
            } else if (live.rulesCast != null) {
               int channelAge = (int)(now - live.releaseTick);
               if (channelAge > live.lastChannelAge) {
                  if (channelAge >= p.channelTicks()) {
                     live.lastChannelAge = channelAge;
                     Tells.drop(caster);
                  } else {
                     live.lastChannelAge = channelAge;
                     double targetRulesYaw = mcYawToRulesYaw(targetMcYaw(cast));
                     List<LivingEntity> nearby = queryBodies(live, p);
                     List<LullabyOfDreamsRules.Body> bodies = new ArrayList<>(nearby.size());
                     Map<String, LivingEntity> byId = new HashMap<>(nearby.size() * 2);

                     for (LivingEntity e : nearby) {
                        String id = e.getUUID().toString();
                        bodies.add(new LullabyOfDreamsRules.Body(id, posOf(e)));
                        byId.put(id, e);
                     }

                     Vec3 casterEye = caster.getEyePosition();
                     List<LullabyOfDreamsRules.Event> events = LullabyOfDreamsRules.tickCone(
                        p, live.rulesCast, channelAge, posOf(caster), targetRulesYaw, bodies, b -> {
                           LivingEntity cand = byId.get(b.id());
                           return cand == null || GreatTreeSanctuarySpell.isAlly(caster, cand) || !Combat.canHarm(caster, cand);
                        }, b -> {
                           LivingEntity cand = byId.get(b.id());
                           return cand != null && isBoss(cand);
                        }, (o, targetPos) -> {
                           Vec3 to = new Vec3(targetPos[0], targetPos[1] + 0.9, targetPos[2]);
                           return !SpellClip.clear(level, casterEye, to, caster);
                        }
                     );
                     LullabyOfDreamsRules.ConeWarning w = LullabyOfDreamsRules.warning(p, channelAge, live.rulesCast.origin, live.rulesCast.yawDeg);
                     if (w != null) {
                        int totalWarn = (int)(live.releaseTick - live.warnStartTick + p.channelTicks());
                        Tells.follow(
                           caster,
                           TellShape.cone(caster.position(), rulesYawToMcYaw(w.yawDeg()), w.reach(), w.halfAngleDeg()),
                           live.warnStartTick,
                           totalWarn,
                           live.warnStartTick + totalWarn
                        );
                     }

                     for (LullabyOfDreamsRules.Event ev : events) {
                        LivingEntity victim = byId.get(ev.id());
                        if (victim != null && victim.isAlive()) {
                           if ("sleep".equals(ev.kind())) {
                              applySleep(live, victim, ev.ticks());
                           } else if ("boss_slow".equals(ev.kind())) {
                              applyBossSlow(live, victim, ev.ticks(), ev.slow());
                           }
                        }
                     }
                  }
               }
            }
         } else {
            CASTS.remove(caster.getUUID(), live);
            Tells.drop(caster);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      LullabyOfDreamsSpell.LiveCast live = CASTS.remove(id);
      if (live != null) {
         Tells.drop(cast.caster());
      }

      if (reason == EndReason.CASTER_GONE) {
         dropOwnedByCaster(id);
      }
   }

   private static void applySleep(LullabyOfDreamsSpell.LiveCast live, LivingEntity victim, int ticks) {
      if (ticks > 0 && live.rulesCast != null) {
         long now = live.level.getGameTime();
         if (victim instanceof ServerPlayer sp) {
            CloverMeleeCombo.stop(sp);
            PacketDistributor.sendToPlayer(sp, new ControlLockPayload(0, ticks), new CustomPacketPayload[0]);
         } else if (victim instanceof Mob mob) {
            mob.getNavigation().stop();
         }

         FighterThrows.interrupt(victim);
         CloverCastService.cancel(victim);
         Tells.interrupt(victim);
         victim.setDeltaMovement(0.0, Math.min(0.0, victim.getDeltaMovement().y), 0.0);
         SLEEPING.put(
            victim.getUUID(),
            new LullabyOfDreamsSpell.SleepHold(live.caster.getUUID(), live.level, victim.getUUID(), victim.position(), now + ticks, live.rulesCast)
         );
      }
   }

   private static void applyBossSlow(LullabyOfDreamsSpell.LiveCast live, LivingEntity victim, int ticks, double slow) {
      if (ticks > 0 && !(slow <= 0.0)) {
         AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            attr.removeModifier(BOSS_SLOW_ID);
            attr.addTransientModifier(new AttributeModifier(BOSS_SLOW_ID, -slow, Operation.ADD_MULTIPLIED_TOTAL));
         }

         BOSS_SLOWS.put(
            victim.getUUID(), new LullabyOfDreamsSpell.BossSlowHold(live.caster.getUUID(), live.level, victim.getUUID(), live.level.getGameTime() + ticks)
         );
      }
   }

   private static void tickHolds() {
      Iterator<LullabyOfDreamsSpell.SleepHold> sleepIt = SLEEPING.values().iterator();

      while (sleepIt.hasNext()) {
         LullabyOfDreamsSpell.SleepHold h = sleepIt.next();
         long now = h.level.getGameTime();
         Entity raw = h.level.getEntity(h.victimId);
         if (RelicSwitch.on(h.level.getServer()) && now < h.until && raw instanceof LivingEntity victim && victim.isAlive() && victim.level() == h.level) {
            victim.setDeltaMovement(0.0, Math.min(0.0, victim.getDeltaMovement().y), 0.0);
            if (victim instanceof Mob mob) {
               mob.getNavigation().stop();
            } else if (victim instanceof ServerPlayer sp) {
               double dx = sp.getX() - h.sleepAt.x;
               double dz = sp.getZ() - h.sleepAt.z;
               if (dx * dx + dz * dz > 0.25) {
                  sp.connection
                     .teleport(
                        new PositionMoveRotation(new Vec3(h.sleepAt.x, sp.getY(), h.sleepAt.z), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT)
                     );
               }
            }
         } else {
            sleepIt.remove();
            if (raw instanceof ServerPlayer spx && spx.isAlive()) {
               PacketDistributor.sendToPlayer(spx, new ControlLockPayload(0, 0), new CustomPacketPayload[0]);
            }
         }
      }

      Iterator<LullabyOfDreamsSpell.BossSlowHold> slowIt = BOSS_SLOWS.values().iterator();

      while (slowIt.hasNext()) {
         LullabyOfDreamsSpell.BossSlowHold h = slowIt.next();
         long now = h.level.getGameTime();
         Entity raw = h.level.getEntity(h.victimId);
         if (!RelicSwitch.on(h.level.getServer())
            || !(now < h.until && raw instanceof LivingEntity victimx)
            || !victimx.isAlive()
            || victimx.level() != h.level) {
            slowIt.remove();
            if (raw instanceof LivingEntity le) {
               removeBossSlowModifier(le);
            }
         }
      }
   }

   private static void onIncomingAttackWhileAsleep(LivingIncomingDamageEvent event) {
      if (!SLEEPING.isEmpty() && !event.getEntity().level().isClientSide()) {
         if (event.getSource().getEntity() instanceof LivingEntity attacker && isSleeping(attacker)) {
            event.setCanceled(true);
         }
      }
   }

   private static void onDamagePost(Post event) {
      if (!SLEEPING.isEmpty()) {
         LivingEntity victim = event.getEntity();
         float dealt = event.getInflictedDamage();
         if (!victim.level().isClientSide() && dealt > 0.0F) {
            LullabyOfDreamsSpell.SleepHold hold = SLEEPING.remove(victim.getUUID());
            if (hold != null) {
               LullabyOfDreamsRules.onDamage(hold.rulesCast, victim.getUUID().toString(), dealt);
               qaWokeByDamage++;
               if (victim instanceof ServerPlayer sp && sp.isAlive()) {
                  PacketDistributor.sendToPlayer(sp, new ControlLockPayload(0, 0), new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   private static boolean isBoss(LivingEntity victim) {
      if (victim.entityTags().contains("blockclover_unbindable") || victim.entityTags().contains("blockclover_relic_boss")) {
         return true;
      } else if (victim instanceof EnderDragon || victim instanceof WitherBoss || victim.is(EntityTypes.BOSSES)) {
         return true;
      } else if (victim.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)victim.getData(CloverAttachments.ENEMY_PROFILE)).kind())) {
         return true;
      } else {
         String kit = Combat.kitOf(victim);
         return kit != null && !kit.isEmpty() && FighterKits.isBossKit(kit);
      }
   }

   private static void removeBossSlowModifier(LivingEntity entity) {
      AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(BOSS_SLOW_ID);
      }
   }

   private static float targetMcYaw(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (!cast.npc()) {
         return caster.getYRot();
      } else {
         Vec3 aim = null;
         if (caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            aim = mob.getTarget().position();
         } else if (cast.aimAtLock() != null) {
            aim = cast.aimAtLock();
         }

         if (aim != null) {
            Vec3 delta = aim.subtract(caster.position());
            if (delta.horizontalDistanceSqr() > 1.0E-4) {
               return CloverAimMath.rotation(delta)[0];
            }
         }

         return caster.getYHeadRot();
      }
   }

   private static List<LivingEntity> queryBodies(LullabyOfDreamsSpell.LiveCast live, LullabyOfDreamsRules.Params p) {
      Vec3 o = live.caster.position();
      double r = p.reachBlocks() + 1.0;
      AABB box = new AABB(o.x - r, o.y - p.heightBelowBlocks() - 1.0, o.z - r, o.x + r, o.y + p.heightAboveBlocks() + 1.0, o.z + r);
      return live.level.getEntitiesOfClass(LivingEntity.class, box, e -> e != live.caster && e.isAlive() && !e.isSpectator());
   }

   private static double[] posOf(LivingEntity e) {
      return new double[]{e.getX(), e.getY(), e.getZ()};
   }

   public static void dropIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         Set<UUID> drop = (Set<UUID>)(ids instanceof Set<UUID> s ? s : new HashSet<>(ids));

         for (UUID id : drop) {
            LullabyOfDreamsSpell.LiveCast live = CASTS.remove(id);
            if (live != null) {
               Tells.drop(live.caster);
            }
         }

         Iterator<LullabyOfDreamsSpell.SleepHold> sleepIt = SLEEPING.values().iterator();

         while (sleepIt.hasNext()) {
            LullabyOfDreamsSpell.SleepHold h = sleepIt.next();
            if (drop.contains(h.casterId) || drop.contains(h.victimId)) {
               sleepIt.remove();
               if (h.level.getEntity(h.victimId) instanceof ServerPlayer sp && sp.isAlive()) {
                  PacketDistributor.sendToPlayer(sp, new ControlLockPayload(0, 0), new CustomPacketPayload[0]);
               }
            }
         }

         Iterator<LullabyOfDreamsSpell.BossSlowHold> slowIt = BOSS_SLOWS.values().iterator();

         while (slowIt.hasNext()) {
            LullabyOfDreamsSpell.BossSlowHold h = slowIt.next();
            if (drop.contains(h.casterId) || drop.contains(h.victimId)) {
               slowIt.remove();
               if (h.level.getEntity(h.victimId) instanceof LivingEntity le) {
                  removeBossSlowModifier(le);
               }
            }
         }
      }
   }

   private static void dropOwnedByCaster(UUID casterId) {
      dropIds(List.of(casterId));
   }

   public static void clearAll() {
      for (LullabyOfDreamsSpell.LiveCast live : CASTS.values()) {
         Tells.drop(live.caster);
      }

      for (LullabyOfDreamsSpell.SleepHold h : SLEEPING.values()) {
         if (h.level.getEntity(h.victimId) instanceof ServerPlayer sp && sp.isAlive()) {
            PacketDistributor.sendToPlayer(sp, new ControlLockPayload(0, 0), new CustomPacketPayload[0]);
         }
      }

      for (LullabyOfDreamsSpell.BossSlowHold hx : BOSS_SLOWS.values()) {
         if (hx.level.getEntity(hx.victimId) instanceof LivingEntity le) {
            removeBossSlowModifier(le);
         }
      }

      CASTS.clear();
      SLEEPING.clear();
      BOSS_SLOWS.clear();
      qaWokeByDamage = 0;
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId);
   }

   public static int qaWokeByDamage() {
      return qaWokeByDamage;
   }

   public static void qaResetCounters() {
      qaWokeByDamage = 0;
   }

   private record BossSlowHold(UUID casterId, ServerLevel level, UUID victimId, long until) {
   }

   private static final class LiveCast {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      long warnStartTick = -1L;
      long releaseTick = -1L;
      boolean released;
      int lastChannelAge = -1;
      @Nullable
      LullabyOfDreamsRules.Cast rulesCast;

      LiveCast(LivingEntity caster, ServerLevel level, long castStart) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
      }
   }

   private record SleepHold(UUID casterId, ServerLevel level, UUID victimId, Vec3 sleepAt, long until, LullabyOfDreamsRules.Cast rulesCast) {
   }
}
