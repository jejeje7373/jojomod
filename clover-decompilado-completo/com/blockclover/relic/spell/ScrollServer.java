package com.blockclover.relic.spell;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicCast;
import com.blockclover.stats.EnemyProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import org.jspecify.annotations.Nullable;

public final class ScrollServer {
   private static final double PROBE_DEPTH = 32.0;
   private static final String RELIC_BOSS_TAG = "blockclover_relic_boss";
   private static boolean registered;
   @Nullable
   private static CrimsonMeteorSpell crimsonMeteor;
   @Nullable
   private static DesertCoffinSpell desertCoffin;
   @Nullable
   private static EmberAshStormSpell emberAshStorm;
   @Nullable
   private static GlacierBreathSpell glacierBreath;
   @Nullable
   private static RequiemOfEchoesSpell requiemOfEchoes;
   @Nullable
   private static MurmurationSpell murmuration;
   private static final List<Consumer<MinecraftServer>> TICK_HOOKS = new ArrayList<>();
   private static final List<Consumer<Set<UUID>>> DROP_HOOKS = new ArrayList<>();
   private static final List<Runnable> CLEAR_HOOKS = new ArrayList<>();

   private ScrollServer() {
   }

   public static void onTick(Consumer<MinecraftServer> hook) {
      if (!TICK_HOOKS.contains(hook)) {
         TICK_HOOKS.add(hook);
      }
   }

   public static void onDrop(Consumer<Set<UUID>> hook) {
      if (!DROP_HOOKS.contains(hook)) {
         DROP_HOOKS.add(hook);
      }
   }

   public static void onClear(Runnable hook) {
      if (!CLEAR_HOOKS.contains(hook)) {
         CLEAR_HOOKS.add(hook);
      }
   }

   static void attach(CrimsonMeteorSpell spell) {
      crimsonMeteor = spell;
   }

   static void attach(DesertCoffinSpell spell) {
      desertCoffin = spell;
   }

   static void attach(EmberAshStormSpell spell) {
      emberAshStorm = spell;
   }

   static void attach(GlacierBreathSpell spell) {
      glacierBreath = spell;
   }

   static void attach(RequiemOfEchoesSpell spell) {
      requiemOfEchoes = spell;
   }

   static void attach(MurmurationSpell spell) {
      murmuration = spell;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof LivingEntity le && le.getRemovalReason() != null) {
               forget(le);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (desertCoffin != null) {
               desertCoffin.pruneExpiredRoots(e.getServer());
            }

            if (requiemOfEchoes != null) {
               requiemOfEchoes.tickDetached(e.getServer());
            }

            if (murmuration != null) {
               murmuration.tickAll(e.getServer());
            }

            ScrollControlServer.tick(e.getServer());

            for (Consumer<MinecraftServer> hook : TICK_HOOKS) {
               hook.accept(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> clear());
      }
   }

   public static void forget(LivingEntity entity) {
      forgetIds(List.of(entity.getUUID()));
   }

   public static void forgetIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         Set<UUID> drop = (Set<UUID>)(ids instanceof Set<UUID> s ? s : new HashSet<>(ids));
         if (crimsonMeteor != null) {
            crimsonMeteor.dropIds(drop);
         }

         if (desertCoffin != null) {
            desertCoffin.dropIds(drop);
         }

         if (emberAshStorm != null) {
            emberAshStorm.dropIds(drop);
         }

         if (glacierBreath != null) {
            glacierBreath.dropIds(drop);
         }

         if (requiemOfEchoes != null) {
            requiemOfEchoes.dropIds(drop);
         }

         if (murmuration != null) {
            murmuration.dropIds(drop);
         }

         ScrollControlServer.dropIds(drop);
         SkywardGaleSpell.dropFor(drop);
         SkySpearThunderfallSpell.dropFor(drop);
         MirrorMasqueradeSpell.dropFor(drop);

         for (Consumer<Set<UUID>> hook : DROP_HOOKS) {
            hook.accept(drop);
         }
      }
   }

   public static void clear() {
      if (crimsonMeteor != null) {
         crimsonMeteor.clearAll();
      }

      if (desertCoffin != null) {
         desertCoffin.clearAll();
      }

      if (emberAshStorm != null) {
         emberAshStorm.clearAll();
      }

      if (glacierBreath != null) {
         glacierBreath.clearAll();
      }

      if (requiemOfEchoes != null) {
         requiemOfEchoes.clearAll();
      }

      if (murmuration != null) {
         murmuration.clearAll();
      }

      ScrollControlServer.clearAll();
      SkywardGaleSpell.clearAll();
      SkySpearThunderfallSpell.clearAll();
      MirrorMasqueradeSpell.clearAll();

      for (Runnable hook : CLEAR_HOOKS) {
         hook.run();
      }
   }

   static Vec3 aim(RelicCast cast, double range) {
      LivingEntity caster = cast.caster();
      if (caster instanceof ServerPlayer player && caster.level() instanceof ServerLevel level) {
         return CloverCastService.aim(player, level, cast.moveId());
      } else {
         if (cast.npc() && HideoutScrollRules.usesScroll(Combat.kitOf(caster), cast.moveId())) {
            if ("scroll_murmuration".equals(cast.moveId())
               && caster instanceof Mob mob
               && caster.level() instanceof ServerLevel level
               && level.getGameTime() - cast.start() == MurmurationSpell.params().windupTicks() + MurmurationSpell.params().orbitTicks()) {
               UUID target = FighterKits.targetId(mob);
               if (target != null && level.getEntity(target) instanceof LivingEntity foe && foe.isAlive() && Combat.canHarm(mob, foe)) {
                  return foe.position();
               }
            }

            if (cast.aimAtLock() != null) {
               return cast.aimAtLock();
            }
         }

         if (caster instanceof Mob mobx && mobx.getTarget() != null && mobx.getTarget().isAlive()) {
            return mobx.getTarget().position();
         } else {
            return cast.aimAtLock() != null ? cast.aimAtLock() : caster.getEyePosition().add(caster.getLookAngle().scale(range));
         }
      }
   }

   static double ground(ServerLevel level, double x, double z, double fromY, double depth) {
      Vec3 from = new Vec3(x, fromY, z);
      if (!level.hasChunkAt(BlockPos.containing(from))) {
         return Double.NaN;
      } else {
         BlockHitResult hit = SpellClip.ground(level, from, from.subtract(0.0, depth, 0.0));
         if (hit.getType() != Type.BLOCK) {
            return Double.NaN;
         } else {
            return !hit.isInside() && !(hit.getLocation().y >= fromY - 1.0E-4) ? hit.getLocation().y : Double.POSITIVE_INFINITY;
         }
      }
   }

   static Vec3 onGround(ServerLevel level, LivingEntity caster, Vec3 spot) {
      for (double up : new double[]{0.5, 2.5, 6.5}) {
         double y = ground(level, spot.x, spot.z, spot.y + up, 32.0);
         if (Double.isFinite(y)) {
            return new Vec3(spot.x, y, spot.z);
         }

         if (Double.isNaN(y)) {
            break;
         }
      }

      double own = ground(level, caster.getX(), caster.getZ(), caster.getY() + 0.05, 32.0);
      return new Vec3(caster.getX(), Double.isFinite(own) ? own : caster.getY(), caster.getZ());
   }

   static List<LivingEntity> near(LivingEntity caster, Vec3 c, double r, double down, double up) {
      return near(caster, new AABB(c.x - r, c.y - down, c.z - r, c.x + r, c.y + up, c.z + r));
   }

   static List<LivingEntity> near(LivingEntity caster, AABB box) {
      return caster.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != caster && e.isAlive() && !e.isSpectator());
   }

   static ScrollAreaRules.Body body(LivingEntity caster, LivingEntity e) {
      boolean ally = CloverLotusCombat.ally(caster, e) || !Combat.canHarm(caster, e);
      return new ScrollAreaRules.Body(e.getX(), e.getY(), e.getZ(), e.getBbHeight(), ally);
   }

   static boolean isBoss(LivingEntity victim) {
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

   static boolean isArmoured(LivingEntity victim) {
      return HitStun.armoured(victim) || CloverMagnaCombat.flightArmoured(victim);
   }

   static boolean hit(LivingEntity caster, LivingEntity victim, String moveId, float damage, Vec3 from, boolean last) {
      HitFeelKey.next(caster, moveId, -1, last);
      double scale = Combat.moveScale(caster) * HideoutScrollRules.power(Combat.kitOf(caster), moveId);
      return Combat.strike(caster, victim, new Strike((float)(damage * scale), -1, 0.0, Strike.Kind.MOVE, 0.0, from));
   }

   static void burn(LivingEntity caster, LivingEntity victim, int stacks) {
      if (stacks > 0) {
         CloverMagnaCombat.applyBurnForQa(caster, victim, stacks);
      }
   }

   static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double dx, double dy, double dz, double speed) {
      level.sendParticles(type, at.x, at.y, at.z, count, dx, dy, dz, speed);
   }
}
