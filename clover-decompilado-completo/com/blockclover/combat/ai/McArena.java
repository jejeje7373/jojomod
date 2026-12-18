package com.blockclover.combat.ai;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Combat;
import com.blockclover.combat.MarsThreat;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import com.blockclover.relic.spell.MirrorMasqueradeSpell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class McArena implements FightArena {
   private static final Map<ServerLevel, McArena> ARENAS = new HashMap<>();
   private final ServerLevel level;
   private final FightMemory memory = new FightMemory();
   private final Random random = new Random();

   private McArena(ServerLevel level) {
      this.level = level;
   }

   public static McArena of(ServerLevel level) {
      return ARENAS.computeIfAbsent(level, McArena::new);
   }

   @Override
   public long now() {
      return this.level.getGameTime();
   }

   @Override
   public List<FightBody> near(Vec3 centre, double radius) {
      List<FightBody> bodies = this.level
         .getEntitiesOfClass(
            LivingEntity.class,
            AABB.ofSize(centre, radius * 2.0, Math.min(24.0, radius * 2.0), radius * 2.0),
            e -> !e.isSpectator() && (e instanceof Player || Combat.claimOf(e).present())
         )
         .stream()
         .map(McBody::new)
         .toList();
      if (!MirrorMasqueradeSpell.anyActive()) {
         return bodies;
      } else {
         List<MirrorMasqueradeCopyEntity> copies = MirrorMasqueradeSpell.copiesNear(this.level, centre, radius);
         if (copies.isEmpty()) {
            return bodies;
         } else {
            ArrayList<FightBody> out = new ArrayList<>(bodies.size() + copies.size());
            out.addAll(bodies);

            for (MirrorMasqueradeCopyEntity copy : copies) {
               out.add(new DecoyBody(copy));
            }

            return out;
         }
      }
   }

   @Nullable
   @Override
   public FightBody find(UUID id) {
      if (this.level.getEntity(id) instanceof LivingEntity living) {
         return new McBody(living);
      } else if (!MirrorMasqueradeSpell.anyActive()) {
         return null;
      } else {
         MirrorMasqueradeCopyEntity copy = MirrorMasqueradeSpell.findCopy(this.level, id);
         return copy == null ? null : new DecoyBody(copy);
      }
   }

   @Nullable
   @Override
   public UUID threatTarget(FightBody fighter) {
      LivingEntity entity = ((McBody)fighter).entity;
      UUID mars = MarsThreat.preferred(entity);
      if (mars != null) {
         return mars;
      } else {
         return MirrorMasqueradeSpell.anyActive() ? MirrorMasqueradeSpell.preferredTargetFor(entity) : null;
      }
   }

   @Override
   public boolean canHarm(FightBody attacker, FightBody victim) {
      if (!(attacker instanceof McBody a)) {
         return false;
      } else if (victim instanceof DecoyBody d) {
         LivingEntity caster = d.copy.caster();
         return !d.copy.isRemoved() && caster != null && MirrorMasqueradeSpell.foe(caster, a.entity);
      } else {
         return victim instanceof McBody v && !v.entity.isRemoved() && !MirrorMasqueradeSpell.isUntargetable(v.entity) && Combat.canHarm(a.entity, v.entity);
      }
   }

   @Nullable
   @Override
   public FightBody ward(FightBody fighter) {
      if (fighter instanceof McBody body) {
         UUID escort = Combat.claimOf(body.entity).escortId().orElse(null);
         return escort == null ? null : this.find(escort);
      } else {
         return null;
      }
   }

   @Override
   public boolean sees(FightBody from, FightBody to) {
      if (!(from instanceof McBody a)) {
         return false;
      } else {
         return to instanceof DecoyBody d
            ? !d.copy.isRemoved() && SpellClip.sees(a.entity, d.copy)
            : to instanceof McBody b && SpellClip.sees(a.entity, b.entity);
      }
   }

   @Override
   public boolean safe(FightBody body, Vec3 point) {
      return walkable((Mob)((McBody)body).entity, point);
   }

   static boolean walkable(Mob mob, Vec3 point) {
      PathType type = floor(mob, point);
      return type == PathType.WALKABLE || type == PathType.WATER_BORDER;
   }

   @Override
   public boolean hazard(FightBody body, Vec3 point) {
      return switch (floor((Mob)((McBody)body).entity, point)) {
         case OPEN, WATER, LAVA, FIRE, FIRE_IN_NEIGHBOR, DAMAGING, POWDER_SNOW, ON_TOP_OF_POWDER_SNOW -> true;
         default -> false;
      };
   }

   private static PathType floor(Mob mob, Vec3 point) {
      for (int dy = 1; dy >= -2; dy--) {
         BlockPos pos = BlockPos.containing(point.x, mob.getY() + dy, point.z);
         if (!mob.level().isLoaded(pos)) {
            return PathType.OPEN;
         }

         PathType type = WalkNodeEvaluator.getPathTypeStatic(mob, pos);
         if (type != PathType.OPEN) {
            return type;
         }
      }

      return PathType.OPEN;
   }

   @Override
   public boolean wall(FightBody body, Vec3 from, Vec3 to) {
      return this.level.isLoaded(BlockPos.containing(to))
         && this.level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, ((McBody)body).entity)).getType() != Type.MISS;
   }

   @Override
   public double difficultyScale() {
      return switch (this.level.getDifficulty()) {
         case EASY, PEACEFUL -> 1.5;
         case NORMAL -> 1.0;
         case HARD -> 0.65;
         default -> throw new MatchException(null, null);
      };
   }

   @Override
   public RandomGenerator random() {
      return this.random;
   }

   @Override
   public FightMemory memory() {
      return this.memory;
   }

   static {
      NeoForge.EVENT_BUS.addListener(event -> ARENAS.clear());
   }
}
