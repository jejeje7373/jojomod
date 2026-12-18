package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.SpellCancel;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class CloverDemonSlayerRpg {
   private static final AttributeModifier SPEED = new AttributeModifier(
      BlockClover.id("demon_slayer_strain"), CloverDemonSlayerRules.GROUND_SPEED_BONUS, Operation.ADD_MULTIPLIED_TOTAL
   );
   private static final CloverDemonSlayerRules.Mark EMPTY = new CloverDemonSlayerRules.Mark(0, 0L);
   private static final AtomicLong NEXT_LUNGE_ID = new AtomicLong(1L);
   private static boolean swingGainAttempted;
   private static boolean swingGainApplied;

   private CloverDemonSlayerRpg() {
   }

   static void beginSwingContact() {
      swingGainAttempted = false;
      swingGainApplied = false;
   }

   static boolean consumeSwingGainAttempted() {
      boolean out = swingGainAttempted;
      swingGainAttempted = false;
      return out;
   }

   static boolean consumeSwingGainApplied() {
      boolean out = swingGainApplied;
      swingGainApplied = false;
      return out;
   }

   static void register() {
      SpellCancel.onCancelled((level, caster, holder, move, at) -> {
         if (holder instanceof ServerPlayer player && CloverUnrealSword.held(player) && Combat.canHarm(player, caster)) {
            gain(player, caster, 1);
         }
      });
   }

   public static boolean active(Player player) {
      return Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_STRAIN));
   }

   public static boolean refreshHeld(ServerPlayer player) {
      update(player, true);
      return active(player);
   }

   static void update(ServerPlayer player, boolean drawn) {
      boolean old = active(player);
      boolean next = player.isAlive() && !player.isSpectator() && CloverDemonSlayerRules.strained(old, drawn, player.getHealth(), player.getMaxHealth());
      if (old != next) {
         if (next) {
            player.setData(CloverAttachments.DEMON_SLAYER_STRAIN, true);
            CloverMoveSounds.strainActivated(player);
         } else {
            player.removeData(CloverAttachments.DEMON_SLAYER_STRAIN);
         }
      }

      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         boolean ground = next && player.onGround() && !player.isInWater() && !player.getAbilities().flying;
         if (ground && !speed.hasModifier(SPEED.id())) {
            speed.addTransientModifier(SPEED);
         } else if (!ground && speed.hasModifier(SPEED.id())) {
            speed.removeModifier(SPEED.id());
         }
      }
   }

   private static CloverDemonSlayerRules.Mark mark(Player owner, LivingEntity target) {
      CloverDemonSlayerRpg.Marks marks = (CloverDemonSlayerRpg.Marks)owner.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_FRACTURES);
      return marks != null && owner.level() == target.level() && target.isAlive() ? marks.targets.getOrDefault(target.getId(), EMPTY) : EMPTY;
   }

   public static int fractures(Player owner, LivingEntity target) {
      return mark(owner, target).countAt(owner.level().getGameTime());
   }

   public static Map<Integer, Integer> fractureCounts(Player owner) {
      CloverDemonSlayerRpg.Marks marks = (CloverDemonSlayerRpg.Marks)owner.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_FRACTURES);
      if (marks == null) {
         return Map.of();
      } else {
         long now = owner.level().getGameTime();
         Map<Integer, Integer> out = new HashMap<>();
         marks.targets.forEach((id, mark) -> out.put(id, mark.countAt(now)));
         return out;
      }
   }

   public static int fractureTicks(Player owner, LivingEntity target) {
      CloverDemonSlayerRules.Mark current = mark(owner, target);
      int cap = Math.max(CloverDemonSlayerRules.MARK_TICKS, current.span());
      return Math.clamp(current.until() - owner.level().getGameTime(), 0, cap);
   }

   public static int fractureSpan(Player owner, LivingEntity target) {
      return Math.max(CloverDemonSlayerRules.MARK_TICKS, mark(owner, target).span());
   }

   public static void gain(ServerPlayer owner, LivingEntity target, int amount) {
      gain(owner, target, amount, 0);
   }

   public static void gain(ServerPlayer owner, LivingEntity target, int amount, int extraTicks) {
      swingGainAttempted = true;
      if (target.isAlive()) {
         swingGainApplied = true;
         replace(owner, target, mark(owner, target).gain(owner.level().getGameTime(), amount, CloverDemonSlayerRules.MARK_TICKS + Math.max(0, extraTicks)));
      }
   }

   public static boolean extend(ServerPlayer owner, LivingEntity target, int extraTicks) {
      if (target.isAlive() && extraTicks > 0) {
         long now = owner.level().getGameTime();
         CloverDemonSlayerRules.Mark current = mark(owner, target);
         if (current.countAt(now) <= 0) {
            return false;
         } else {
            replace(owner, target, current.extend(now, extraTicks));
            return true;
         }
      } else {
         return false;
      }
   }

   public static void consume(ServerPlayer owner, LivingEntity target) {
      replace(owner, target, EMPTY);
   }

   private static void replace(ServerPlayer owner, LivingEntity target, CloverDemonSlayerRules.Mark mark) {
      long now = owner.level().getGameTime();
      CloverDemonSlayerRpg.Marks old = (CloverDemonSlayerRpg.Marks)owner.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_FRACTURES);
      HashMap<Integer, CloverDemonSlayerRules.Mark> next = old == null ? new HashMap<>() : new HashMap<>(old.targets);
      next.values().removeIf(value -> value.until() <= now);
      if (mark.count() > 0) {
         next.put(target.getId(), mark);
      } else {
         next.remove(target.getId());
      }

      if (next.isEmpty()) {
         owner.removeData(CloverAttachments.DEMON_SLAYER_FRACTURES);
      } else {
         owner.setData(CloverAttachments.DEMON_SLAYER_FRACTURES, new CloverDemonSlayerRpg.Marks(next));
      }
   }

   static void page(ServerPlayer player, @Nullable LivingEntity target, long ready) {
      if (target == null) {
         player.removeData(CloverAttachments.DEMON_SLAYER_FLANK);
      } else {
         SkillBuild build = CloverSkills.of(player);
         long until = ready + CloverDemonSlayerRules.FLANK_WINDOW;
         player.setData(
            CloverAttachments.DEMON_SLAYER_FLANK, new CloverDemonSlayerRpg.Flank(target.getUUID(), ready, until, until, NEXT_LUNGE_ID.getAndIncrement(), build)
         );
         CloverAstaKit.armDashCut(player, build, ready);
      }
   }

   public static long lungeId(ServerPlayer player) {
      CloverDemonSlayerRpg.Flank flank = (CloverDemonSlayerRpg.Flank)player.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_FLANK);
      return flank == null ? 0L : flank.lungeId;
   }

   public static void armFlankForQa(ServerPlayer player, LivingEntity target, long readyTick) {
      page(player, target, readyTick);
   }

   @Nullable
   static UUID takeFlank(ServerPlayer player, long now) {
      CloverDemonSlayerRpg.TakenFlank taken = takeFlankDetailed(player, now);
      return taken == null ? null : taken.target();
   }

   @Nullable
   static CloverDemonSlayerRpg.TakenFlank takeFlankDetailed(ServerPlayer player, long now) {
      CloverDemonSlayerRpg.Flank flank = (CloverDemonSlayerRpg.Flank)player.getExistingDataOrNull(CloverAttachments.DEMON_SLAYER_FLANK);
      if (flank == null) {
         return null;
      } else {
         player.removeData(CloverAttachments.DEMON_SLAYER_FLANK);
         return now >= flank.ready && now <= flank.until
            ? new CloverDemonSlayerRpg.TakenFlank(flank.target, flank.lungeId, Math.max(0L, now - flank.baseUntil), flank.build)
            : null;
      }
   }

   public record Flank(UUID target, long ready, long baseUntil, long until, long lungeId, SkillBuild build) {
      public Flank(UUID target, long ready, long until) {
         this(target, ready, until, until, 0L, SkillBuild.EMPTY);
      }
   }

   public record Marks(Map<Integer, CloverDemonSlayerRules.Mark> targets) {
      public static final CloverDemonSlayerRpg.Marks NONE = new CloverDemonSlayerRpg.Marks(Map.of());
      public static final StreamCodec<ByteBuf, CloverDemonSlayerRpg.Marks> CODEC = StreamCodec.of((buf, marks) -> {
         buf.writeInt(marks.targets.size());
         marks.targets.forEach((id, mark) -> buf.writeInt(id).writeByte(mark.count()).writeLong(mark.until()).writeInt(mark.span()));
      }, buf -> {
         HashMap<Integer, CloverDemonSlayerRules.Mark> targets = new HashMap<>();
         int count = buf.readInt();

         for (int i = 0; i < count; i++) {
            targets.put(buf.readInt(), new CloverDemonSlayerRules.Mark(buf.readByte(), buf.readLong(), buf.readInt()));
         }

         return new CloverDemonSlayerRpg.Marks(targets);
      });

      public Marks(Map<Integer, CloverDemonSlayerRules.Mark> targets) {
         targets = Map.copyOf(targets);
         this.targets = targets;
      }
   }

   public record TakenFlank(UUID target, long lungeId, long lateBy, SkillBuild build) {
   }
}
