package com.blockclover.relic.spell;

import com.blockclover.BlockClover;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ai.KnightTrialRecovery;
import com.blockclover.relic.RelicSwitch;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class ScrollControlServer {
   private static final Identifier GLACIER_SLOW_ID = BlockClover.id("glacier_breath_slow");
   private static final Map<UUID, ScrollControlServer.SilenceEntry> SILENCED = new HashMap<>();
   private static final Map<UUID, Long> SILENCE_IMMUNE_UNTIL = new HashMap<>();
   private static final Map<UUID, ScrollControlServer.SlowEntry> SLOWED = new HashMap<>();
   private static final Map<UUID, ScrollControlServer.FreezeEntry> FROZEN = new HashMap<>();
   private static final Map<ScrollControlServer.FrostKey, ScrollControlServer.FrostBlock> FROSTED_WATER = new HashMap<>();
   private static final Set<UUID> QA_FREEZE_RESISTED = new HashSet<>();
   private static final Set<UUID> QA_SILENCE_RESISTED = new HashSet<>();
   private static final Map<UUID, Double> QA_LAST_EFFECTIVE_SLOW = new HashMap<>();

   private ScrollControlServer() {
   }

   static boolean isBoss(LivingEntity victim) {
      return ScrollServer.isBoss(victim) || KnightTrialRecovery.knight(Combat.kitOf(victim));
   }

   static boolean isArmoured(LivingEntity victim) {
      return ScrollServer.isArmoured(victim);
   }

   static boolean applySilence(LivingEntity caster, LivingEntity victim, int baseTicks) {
      if (!(victim.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer()))) {
         return false;
      } else if (victim.isAlive() && !victim.isSpectator()) {
         long now = level.getGameTime();
         boolean immune = now < SILENCE_IMMUNE_UNTIL.getOrDefault(victim.getUUID(), Long.MIN_VALUE);
         int duration = ScrollControlRules.silenceTicks(baseTicks, isBoss(victim), isArmoured(victim), immune);
         if (duration <= 0) {
            QA_SILENCE_RESISTED.add(victim.getUUID());
            ScrollServer.particles(level, ParticleTypes.ENCHANTED_HIT, victim.position().add(0.0, 1.1, 0.0), 8, 0.35, 0.35, 0.35, 0.05);
            return false;
         } else {
            QA_SILENCE_RESISTED.remove(victim.getUUID());
            SILENCED.put(victim.getUUID(), new ScrollControlServer.SilenceEntry(caster.getUUID(), level, victim.getUUID(), now + duration));
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean isSilenced(@Nullable LivingEntity entity) {
      if (entity != null && entity.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         ScrollControlServer.SilenceEntry entry = SILENCED.get(entity.getUUID());
         if (entry == null) {
            return false;
         } else if (entry.level == level && entity.isAlive() && level.getGameTime() < entry.until) {
            return true;
         } else {
            SILENCED.remove(entity.getUUID(), entry);
            return false;
         }
      } else {
         return false;
      }
   }

   static void updateGlacierSlow(LivingEntity caster, LivingEntity victim, double rawSlow, double decayPerTick) {
      if (victim.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         UUID id = victim.getUUID();
         if (!(rawSlow <= 1.0E-6) && victim.isAlive()) {
            long now = level.getGameTime();
            double effective = ScrollControlRules.effectiveSlow(rawSlow, isBoss(victim), isArmoured(victim));
            SLOWED.put(id, new ScrollControlServer.SlowEntry(caster.getUUID(), level, id, rawSlow, Math.max(0.005, decayPerTick), now));
            QA_LAST_EFFECTIVE_SLOW.put(id, effective);
            applySlowModifier(victim, effective);
         } else {
            removeSlow(victim);
            SLOWED.remove(id);
         }
      }
   }

   private static void applySlowModifier(LivingEntity victim, double effectiveSlow) {
      AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         if (effectiveSlow <= 1.0E-6) {
            attr.removeModifier(GLACIER_SLOW_ID);
         } else {
            attr.addOrUpdateTransientModifier(new AttributeModifier(GLACIER_SLOW_ID, -effectiveSlow, Operation.ADD_MULTIPLIED_TOTAL));
            victim.setSprinting(false);
         }
      }
   }

   private static void removeSlow(LivingEntity victim) {
      AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(GLACIER_SLOW_ID);
      }
   }

   static boolean applyFreeze(LivingEntity caster, LivingEntity victim, int baseTicks) {
      if (!(victim.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer()))) {
         return false;
      } else if (victim.isAlive() && !victim.isSpectator()) {
         boolean alreadyBound = Binds.isBound(victim) || TomePowersServer.isBoundByTome(victim.getUUID());
         int ticks = ScrollControlRules.freezeTicks(baseTicks, isBoss(victim), isArmoured(victim), alreadyBound, Binds.isBindImmune(victim));
         if (ticks <= 0) {
            QA_FREEZE_RESISTED.add(victim.getUUID());
            ScrollServer.particles(level, ParticleTypes.ENCHANTED_HIT, victim.position().add(0.0, 1.0, 0.0), 8, 0.35, 0.35, 0.35, 0.05);
            return false;
         } else if (Binds.bind(victim, victim.position(), 1.5, ticks, false)) {
            QA_FREEZE_RESISTED.remove(victim.getUUID());
            FROZEN.put(victim.getUUID(), new ScrollControlServer.FreezeEntry(caster.getUUID(), level, victim.getUUID(), level.getGameTime() + ticks));
            return true;
         } else {
            QA_FREEZE_RESISTED.add(victim.getUUID());
            return false;
         }
      } else {
         return false;
      }
   }

   static boolean frostWater(ServerLevel level, BlockPos pos, UUID casterId, int ticks) {
      if (ticks > 0 && level.hasChunkAt(pos)) {
         BlockState cur = level.getBlockState(pos);
         ScrollControlServer.FrostKey key = new ScrollControlServer.FrostKey(level, pos.immutable());
         long until = level.getGameTime() + ticks;
         if (FROSTED_WATER.containsKey(key)) {
            FROSTED_WATER.put(key, new ScrollControlServer.FrostBlock(casterId, Math.max(FROSTED_WATER.get(key).until(), until)));
            return true;
         } else if (!cur.is(Blocks.WATER) || cur.getFluidState().getAmount() < 8) {
            return false;
         } else if (!level.getBlockState(pos.above()).isAir()) {
            return false;
         } else {
            level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
            FROSTED_WATER.put(key, new ScrollControlServer.FrostBlock(casterId, until));
            return true;
         }
      } else {
         return false;
      }
   }

   private static void thawWater(ScrollControlServer.FrostKey key) {
      if (key.level.hasChunkAt(key.pos)) {
         if (key.level.getBlockState(key.pos).is(Blocks.FROSTED_ICE)) {
            key.level.setBlockAndUpdate(key.pos, Blocks.WATER.defaultBlockState());
         }
      }
   }

   static void tick(MinecraftServer server) {
      if (!SILENCED.isEmpty()) {
         Iterator<ScrollControlServer.SilenceEntry> it = SILENCED.values().iterator();

         while (it.hasNext()) {
            ScrollControlServer.SilenceEntry e = it.next();
            long now = e.level.getGameTime();
            if (!(now < e.until && e.level.getEntity(e.victimId) instanceof LivingEntity le) || !le.isAlive() || !RelicSwitch.on(server)) {
               if (now >= e.until) {
                  SILENCE_IMMUNE_UNTIL.put(e.victimId, now + 40L);
               }

               it.remove();
            }
         }
      }

      if (!SILENCE_IMMUNE_UNTIL.isEmpty()) {
         long now = server.overworld().getGameTime();
         SILENCE_IMMUNE_UNTIL.entrySet().removeIf(e -> now >= e.getValue());
      }

      if (!SLOWED.isEmpty()) {
         Iterator<ScrollControlServer.SlowEntry> it = SLOWED.values().iterator();

         while (it.hasNext()) {
            ScrollControlServer.SlowEntry s = it.next();
            long now = s.level.getGameTime();
            Entity ent = s.level.getEntity(s.victimId);
            if (ent instanceof LivingEntity le && le.isAlive() && RelicSwitch.on(server)) {
               if (now > s.lastChannelTick) {
                  s.rawSlow = Math.max(0.0, s.rawSlow - s.decayPerTick);
                  if (s.rawSlow <= 1.0E-6) {
                     removeSlow(le);
                     it.remove();
                  } else {
                     double effective = ScrollControlRules.effectiveSlow(s.rawSlow, isBoss(le), isArmoured(le));
                     applySlowModifier(le, effective);
                  }
               }
            } else {
               if (ent instanceof LivingEntity lex) {
                  removeSlow(lex);
               }

               it.remove();
            }
         }
      }

      if (!FROZEN.isEmpty()) {
         Iterator<ScrollControlServer.FreezeEntry> it = FROZEN.values().iterator();

         while (it.hasNext()) {
            ScrollControlServer.FreezeEntry f = it.next();
            long now = f.level.getGameTime();
            if (!(now < f.until && f.level.getEntity(f.victimId) instanceof LivingEntity lex) || !lex.isAlive() || !Binds.isBound(lex)) {
               it.remove();
            }
         }
      }

      if (!FROSTED_WATER.isEmpty()) {
         Iterator<Entry<ScrollControlServer.FrostKey, ScrollControlServer.FrostBlock>> it = FROSTED_WATER.entrySet().iterator();

         while (it.hasNext()) {
            Entry<ScrollControlServer.FrostKey, ScrollControlServer.FrostBlock> entry = it.next();
            if (!RelicSwitch.on(server) || entry.getKey().level.getGameTime() >= entry.getValue().until()) {
               thawWater(entry.getKey());
               it.remove();
            }
         }
      }
   }

   static void dropIds(Set<UUID> drop) {
      if (!drop.isEmpty()) {
         SILENCED.values().removeIf(e -> drop.contains(e.casterId) || drop.contains(e.victimId));
         SILENCE_IMMUNE_UNTIL.keySet().removeAll(drop);
         Iterator<ScrollControlServer.SlowEntry> slowIt = SLOWED.values().iterator();

         while (slowIt.hasNext()) {
            ScrollControlServer.SlowEntry s = slowIt.next();
            if (drop.contains(s.casterId) || drop.contains(s.victimId)) {
               if (s.level.getEntity(s.victimId) instanceof LivingEntity le) {
                  removeSlow(le);
               }

               slowIt.remove();
            }
         }

         Iterator<ScrollControlServer.FreezeEntry> freezeIt = FROZEN.values().iterator();

         while (freezeIt.hasNext()) {
            ScrollControlServer.FreezeEntry f = freezeIt.next();
            if (drop.contains(f.casterId) || drop.contains(f.victimId)) {
               if (f.level.getEntity(f.victimId) instanceof LivingEntity le && le.isAlive()) {
                  Binds.free(le);
               }

               freezeIt.remove();
            }
         }

         Iterator<Entry<ScrollControlServer.FrostKey, ScrollControlServer.FrostBlock>> frostIt = FROSTED_WATER.entrySet().iterator();

         while (frostIt.hasNext()) {
            Entry<ScrollControlServer.FrostKey, ScrollControlServer.FrostBlock> entry = frostIt.next();
            if (drop.contains(entry.getValue().casterId())) {
               thawWater(entry.getKey());
               frostIt.remove();
            }
         }
      }
   }

   static void clearAll() {
      for (ScrollControlServer.SlowEntry s : SLOWED.values()) {
         if (s.level.getEntity(s.victimId) instanceof LivingEntity le) {
            removeSlow(le);
         }
      }

      for (ScrollControlServer.FreezeEntry f : FROZEN.values()) {
         if (f.level.getEntity(f.victimId) instanceof LivingEntity le && le.isAlive()) {
            Binds.free(le);
         }
      }

      for (ScrollControlServer.FrostKey key : FROSTED_WATER.keySet()) {
         thawWater(key);
      }

      SILENCED.clear();
      SILENCE_IMMUNE_UNTIL.clear();
      SLOWED.clear();
      FROZEN.clear();
      FROSTED_WATER.clear();
      QA_FREEZE_RESISTED.clear();
      QA_SILENCE_RESISTED.clear();
      QA_LAST_EFFECTIVE_SLOW.clear();
   }

   public static boolean qaFreezeResisted(UUID victimId) {
      return QA_FREEZE_RESISTED.contains(victimId);
   }

   public static boolean qaSilenceResisted(UUID victimId) {
      return QA_SILENCE_RESISTED.contains(victimId);
   }

   public static double qaLastEffectiveSlow(UUID victimId) {
      return QA_LAST_EFFECTIVE_SLOW.getOrDefault(victimId, 0.0);
   }

   public static int qaFrostedWaterCount() {
      return FROSTED_WATER.size();
   }

   public static boolean qaIsFrozenByGlacier(UUID victimId) {
      return FROZEN.containsKey(victimId);
   }

   private record FreezeEntry(UUID casterId, ServerLevel level, UUID victimId, long until) {
   }

   private record FrostBlock(UUID casterId, long until) {
   }

   private record FrostKey(ServerLevel level, BlockPos pos) {
   }

   private record SilenceEntry(UUID casterId, ServerLevel level, UUID victimId, long until) {
   }

   private static final class SlowEntry {
      final UUID casterId;
      final ServerLevel level;
      final UUID victimId;
      double rawSlow;
      double decayPerTick;
      long lastChannelTick;

      SlowEntry(UUID casterId, ServerLevel level, UUID victimId, double rawSlow, double decayPerTick, long lastChannelTick) {
         this.casterId = casterId;
         this.level = level;
         this.victimId = victimId;
         this.rawSlow = rawSlow;
         this.decayPerTick = decayPerTick;
         this.lastChannelTick = lastChannelTick;
      }
   }
}
