package com.blockclover.relic.spell;

import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.VeilOfNightPayload;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class VeilOfNightSpell implements RelicSpell {
   private static final Map<UUID, VeilOfNightSpell.Live> DOMES = new HashMap<>();
   private static final Set<UUID> CUT_PROJECTILES = new HashSet<>();
   private static final Map<VeilOfNightSpell.SpellShotKey, Long> CUT_SPELL_SHOTS = new HashMap<>();
   private static boolean registered;

   @Override
   public String moveId() {
      return "scroll_veil_of_night";
   }

   @Override
   public void onRegister() {
      register();
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropFor(ids);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!DOMES.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            VeilOfNightSpell.Live live = e.getTarget() instanceof LivingEntity c ? DOMES.get(c.getUUID()) : null;
            if (live != null && live.caster == e.getTarget() && e.getEntity() instanceof ServerPlayer p) {
               PacketDistributor.sendToPlayer(p, live.payload(false), new CustomPacketPayload[0]);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!DOMES.isEmpty() && !e.getEntity().level().isClientSide()) {
               LivingEntity target = e.getNewAboutToBeSetTarget();
               if (target != null && !canTarget(e.getEntity(), target)) {
                  e.setNewAboutToBeSetTarget(null);
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof LivingEntity le && le.getRemovalReason() != null) {
               dropFor(List.of(le.getUUID()));
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, VeilOfNightSpell::onIncomingDamage);
         NeoForge.EVENT_BUS.addListener(e -> clearAllStatic());
      }
   }

   public static boolean canTarget(LivingEntity viewer, LivingEntity target) {
      if (!DOMES.isEmpty() && !viewer.level().isClientSide()) {
         double[] eye = new double[]{viewer.getX(), viewer.getEyeY(), viewer.getZ()};
         double[] targetPos = new double[]{target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ()};
         boolean boss = ScrollServer.isBoss(viewer);
         boolean armoured = ScrollServer.isArmoured(viewer);

         for (VeilOfNightSpell.Live live : DOMES.values()) {
            if (live.level == viewer.level() && live.standing() && isHostile(live.caster, viewer)) {
               VeilOfNightRules.Viewer v = new VeilOfNightRules.Viewer(true, eye, boss, armoured);
               if (!VeilOfNightRules.seesEffective(live.anchor, v, targetPos, live.age())) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return true;
      }
   }

   public static void dropFor(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         for (UUID id : ids) {
            VeilOfNightSpell.Live live = DOMES.get(id);
            if (live != null) {
               remove(live, true);
            }
         }
      }
   }

   void dropIds(Set<UUID> drop) {
      dropFor(drop);
   }

   void clearAll() {
      clearAllStatic();
   }

   private static void clearAllStatic() {
      for (VeilOfNightSpell.Live live : List.copyOf(DOMES.values())) {
         remove(live, false);
      }

      CUT_PROJECTILES.clear();
      CUT_SPELL_SHOTS.clear();
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         VeilOfNightSpell.Live live = DOMES.get(caster.getUUID());
         if (live != null && live.castStart != cast.start()) {
            remove(live, true);
            live = null;
         }

         if (live == null && age >= 14) {
            Vec3 grounded = ScrollServer.onGround(level, caster, caster.position());
            live = new VeilOfNightSpell.Live(caster, level, cast.start(), grounded);
            DOMES.put(caster.getUUID(), live);
            send(live, false);
         }

         if (live != null) {
            step(live);
         }
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         VeilOfNightSpell.Live live = DOMES.get(caster.getUUID());
         if (live == null || live.castStart != cast.start()) {
            if (live != null) {
               remove(live, true);
            }

            Vec3 grounded = ScrollServer.onGround(level, caster, caster.position());
            live = new VeilOfNightSpell.Live(caster, level, cast.start(), grounded);
            DOMES.put(caster.getUUID(), live);
            send(live, false);
         }

         live.released = true;
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      VeilOfNightSpell.Live live = DOMES.get(cast.caster().getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (!live.released || reason == EndReason.CASTER_GONE) {
            remove(live, true);
         }
      }
   }

   private static void tickAll() {
      for (VeilOfNightSpell.Live live : List.copyOf(DOMES.values())) {
         if (!live.caster.isRemoved() && live.caster.isAlive() && live.caster.level() == live.level && RelicSwitch.on(live.level.getServer())) {
            step(live);
         } else {
            remove(live, true);
         }
      }

      if (DOMES.isEmpty()) {
         CUT_PROJECTILES.clear();
         CUT_SPELL_SHOTS.clear();
      }
   }

   private static void step(VeilOfNightSpell.Live live) {
      long now = live.level.getGameTime();
      if (now != live.lastTicked) {
         live.lastTicked = now;
         int age = live.age();
         if (live.standing()) {
            trackProjectiles(live, age);
            if ((age & 3) == 0) {
               enforceMobBlindness(live, age);
            }
         } else if (!live.prevProjPos.isEmpty()) {
            live.prevProjPos.clear();
         }

         if (age >= VeilOfNightRules.goneAt()) {
            remove(live, true);
         }
      }
   }

   private static void trackProjectiles(VeilOfNightSpell.Live live, int age) {
      List<Projectile> nearby = live.level.getEntitiesOfClass(Projectile.class, live.projBox, p -> p.isAlive() && !p.isRemoved() && !p.onGround());
      Set<Integer> seen = new HashSet<>(nearby.size());

      for (Projectile proj : nearby) {
         int id = proj.getId();
         seen.add(id);
         Vec3 cur = proj.position();
         Vec3 prev = live.prevProjPos.getOrDefault(id, new Vec3(proj.xo, proj.yo, proj.zo));
         live.prevProjPos.put(id, cur);
         if (!CUT_PROJECTILES.contains(proj.getUUID()) && isHostileProjectile(live.caster, proj)) {
            VeilOfNightRules.ShotResult res = VeilOfNightRules.stepProjectile(
               live.anchor, new VeilOfNightRules.Shot(1.0, true, false), new double[]{prev.x, prev.y, prev.z}, new double[]{cur.x, cur.y, cur.z}, age
            );
            if (res.cut()) {
               CUT_PROJECTILES.add(proj.getUUID());
               live.cutCount++;
            }
         }
      }

      live.prevProjPos.keySet().retainAll(seen);
   }

   private static void enforceMobBlindness(VeilOfNightSpell.Live live, int age) {
      for (Mob mob : live.level.getEntitiesOfClass(Mob.class, live.mobBox, m -> m.isAlive() && m.getTarget() != null && isHostile(live.caster, m))) {
         LivingEntity target = mob.getTarget();
         if (target != null) {
            double[] eye = new double[]{mob.getX(), mob.getEyeY(), mob.getZ()};
            double[] tp = new double[]{target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ()};
            VeilOfNightRules.Viewer v = new VeilOfNightRules.Viewer(true, eye, ScrollServer.isBoss(mob), ScrollServer.isArmoured(mob));
            if (!VeilOfNightRules.seesEffective(live.anchor, v, tp, age)) {
               mob.setTarget(null);
            }
         }
      }
   }

   private static void onIncomingDamage(LivingIncomingDamageEvent event) {
      if (!DOMES.isEmpty() && !event.isCanceled()) {
         LivingEntity victim = event.getEntity();
         if (!victim.level().isClientSide()) {
            DamageSource source = event.getSource();
            if (!source.is(DamageTypes.THORNS)) {
               if (source.getDirectEntity() instanceof Projectile proj) {
                  if (CUT_PROJECTILES.contains(proj.getUUID())) {
                     event.setAmount((float)(event.getAmount() * 0.5));
                  } else {
                     Vec3 hitPos = victim.getBoundingBox().getCenter();

                     for (VeilOfNightSpell.Live live : DOMES.values()) {
                        if (live.level == victim.level() && live.standing() && isHostileProjectile(live.caster, proj)) {
                           Vec3 prev = live.prevProjPos.getOrDefault(proj.getId(), new Vec3(proj.xo, proj.yo, proj.zo));
                           if (VeilOfNightRules.enters(live.anchor, new double[]{prev.x, prev.y, prev.z}, new double[]{hitPos.x, hitPos.y, hitPos.z})) {
                              CUT_PROJECTILES.add(proj.getUUID());
                              live.cutCount++;
                              event.setAmount((float)(event.getAmount() * 0.5));
                              return;
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static float rangedSpellScale(LivingEntity victim, LivingEntity attacker, Vec3 approach, String moveId, long castStart) {
      if (!DOMES.isEmpty() && !victim.level().isClientSide() && attacker != victim) {
         Vec3 dest = victim.getBoundingBox().getCenter();
         double[] from = new double[]{approach.x, approach.y, approach.z};
         double[] to = new double[]{dest.x, dest.y, dest.z};
         long now = victim.level().getGameTime();

         for (VeilOfNightSpell.Live live : DOMES.values()) {
            if (live.level == victim.level() && live.standing() && isHostile(live.caster, attacker) && VeilOfNightRules.enters(live.anchor, from, to)) {
               VeilOfNightSpell.SpellShotKey key = new VeilOfNightSpell.SpellShotKey(
                  attacker.getUUID(), moveId == null ? "" : moveId, castStart, victim.getUUID()
               );
               Long prevTick = CUT_SPELL_SHOTS.get(key);
               if (prevTick != null && prevTick == now) {
                  return 1.0F;
               }

               CUT_SPELL_SHOTS.put(key, now);
               live.cutCount++;
               return 0.5F;
            }
         }

         return 1.0F;
      } else {
         return 1.0F;
      }
   }

   private static void remove(VeilOfNightSpell.Live live, boolean notify) {
      DOMES.remove(live.caster.getUUID(), live);
      live.prevProjPos.clear();
      if (notify) {
         send(live, true);
      }
   }

   private static void send(VeilOfNightSpell.Live live, boolean gone) {
      VeilOfNightPayload payload = live.payload(gone);
      PacketDistributor.sendToPlayersNear(live.level, null, live.anchor[0], live.anchor[1], live.anchor[2], 128.0, payload, new CustomPacketPayload[0]);
      if (live.caster instanceof ServerPlayer sp && !sp.hasDisconnected() && sp.distanceToSqr(live.anchor[0], live.anchor[1], live.anchor[2]) > 14400.0) {
         PacketDistributor.sendToPlayer(sp, payload, new CustomPacketPayload[0]);
      }
   }

   private static boolean isHostile(LivingEntity caster, LivingEntity other) {
      return other != caster && !CloverLotusCombat.ally(caster, other) && Combat.canHarm(caster, other);
   }

   private static boolean isHostileProjectile(LivingEntity caster, Projectile proj) {
      Entity owner = proj.getOwner();
      if (owner == null) {
         return true;
      } else {
         return owner instanceof LivingEntity le ? isHostile(caster, le) : true;
      }
   }

   @Nullable
   public static VeilOfNightSpell.QaView qa(LivingEntity caster) {
      VeilOfNightSpell.Live live = DOMES.get(caster.getUUID());
      return live == null
         ? null
         : new VeilOfNightSpell.QaView(live.anchor[0], live.anchor[1], live.anchor[2], live.released, live.standing(), live.age(), live.cutCount);
   }

   public static boolean qaProjectileCut(UUID projectileId) {
      return CUT_PROJECTILES.contains(projectileId);
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      final double[] anchor;
      final AABB projBox;
      final AABB mobBox;
      boolean released;
      long lastTicked = Long.MIN_VALUE;
      int cutCount;
      final Map<Integer, Vec3> prevProjPos = new HashMap<>();

      Live(LivingEntity caster, ServerLevel level, long castStart, Vec3 pos) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         this.anchor = new double[]{pos.x, pos.y, pos.z};
         this.projBox = new AABB(pos.x - 5.0 - 4.0, pos.y - 5.0 - 2.0, pos.z - 5.0 - 4.0, pos.x + 5.0 + 4.0, pos.y + 5.0 + 2.0, pos.z + 5.0 + 4.0);
         this.mobBox = new AABB(pos.x - 5.0 - 1.0, pos.y - 5.0 - 1.0, pos.z - 5.0 - 1.0, pos.x + 5.0 + 1.0, pos.y + 5.0 + 1.0, pos.z + 5.0 + 1.0);
      }

      int age() {
         return (int)(this.level.getGameTime() - this.castStart);
      }

      boolean standing() {
         return this.released && VeilOfNightRules.active(this.age());
      }

      VeilOfNightPayload payload(boolean gone) {
         return new VeilOfNightPayload(this.caster.getId(), this.castStart, this.anchor[0], this.anchor[1], this.anchor[2], gone);
      }
   }

   public record QaView(double x, double y, double z, boolean released, boolean standing, int age, int cutCount) {
   }

   private record SpellShotKey(UUID attacker, String move, long castStart, UUID victim) {
   }
}
