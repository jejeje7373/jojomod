package com.blockclover.quest.site;

import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class StrongholdEncounters {
   private static final float BOSS_LOOK_SCALE = 1.12F;
   private static final int GROUND_SEARCH_REACH = 4;
   private static final int TOWER_DECK_REACH = 2;
   private static final int TOWER_LADDER_SCAN_RADIUS = 3;

   private StrongholdEncounters() {
   }

   public static List<Mob> spawnGarrison(ServerLevel level, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      return spawnWave(level, StrongholdEncounterRules.GARRISON_SLOTS, "stronghold_garrison", owner, immediateTarget);
   }

   public static List<Mob> spawnGateWave(ServerLevel level, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      return spawnWave(level, StrongholdEncounterRules.GATE_WAVE_SLOTS, "stronghold_gate", owner, immediateTarget);
   }

   public static List<Mob> spawnYardWave(ServerLevel level, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      return spawnWave(level, StrongholdEncounterRules.YARD_WAVE_SLOTS, "stronghold_yard", owner, immediateTarget);
   }

   public static List<Mob> spawnWave(
      ServerLevel level, List<StrongholdEncounterRules.Slot> slots, String groupId, @Nullable UUID owner, @Nullable LivingEntity immediateTarget
   ) {
      if (slots != null && !slots.isEmpty()) {
         Vec3 gateOrigin = resolveOrigin(level, "gate", immediateTarget);
         Vec3 hallOrigin = resolveOrigin(level, "boss_door", immediateTarget);
         Vec3 playerGround = immediateTarget == null ? null : SiteGround.groundOf(level, immediateTarget.position());
         String sharedGroup = groupId != null && !groupId.isBlank() ? groupId.trim() : "stronghold_garrison";
         List<Mob> spawned = new ArrayList<>(slots.size());

         for (StrongholdEncounterRules.Slot slot : slots) {
            Vec3 origin = slot.zone() == StrongholdEncounterRules.Zone.BOSS_HALL ? hallOrigin : gateOrigin;
            Vec3 spot = resolveSlotSpot(level, slot, origin, playerGround);
            if (spot != null && level.isPositionEntityTicking(BlockPos.containing(spot))) {
               Vec3 facing = facingTarget(slot, origin, immediateTarget);
               float yaw = yawToward(spot, facing);
               Component name = "hage_stronghold_boss".equals(slot.kit()) ? Component.translatable("blockclover.prelude.enemy.hage_stronghold_boss") : null;
               Mob mob = FighterKits.spawnEncounter(level, slot.kit(), slot.level(), spot, yaw, owner, slot.role(), name, true, immediateTarget);
               if (mob != null) {
                  FighterKits.setGroup(mob, sharedGroup);
                  spawned.add(mob);
               }
            }
         }

         return List.copyOf(spawned);
      } else {
         return List.of();
      }
   }

   @Nullable
   public static Mob spawnBoss(ServerLevel level, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      Vec3 hallOrigin = resolveOrigin(level, "boss_door", immediateTarget);
      Vec3 playerGround = immediateTarget == null ? null : SiteGround.groundOf(level, immediateTarget.position());
      Vec3 spot = resolveSlotSpot(level, StrongholdEncounterRules.BOSS_SLOT, hallOrigin, playerGround);
      if (spot != null && level.isPositionEntityTicking(BlockPos.containing(spot))) {
         Vec3 facing = facingTarget(StrongholdEncounterRules.BOSS_SLOT, hallOrigin, immediateTarget);
         return spawnBossAtUnchecked(level, spot, yawToward(spot, facing), owner, immediateTarget, "stronghold_boss");
      } else {
         return null;
      }
   }

   public static List<Mob> spawnBossWithHelpers(ServerLevel level, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      List<StrongholdEncounterRules.Slot> roster = new ArrayList<>(1 + StrongholdEncounterRules.BOSS_HELPER_SLOTS.size());
      roster.add(StrongholdEncounterRules.BOSS_SLOT);
      roster.addAll(StrongholdEncounterRules.BOSS_HELPER_SLOTS);
      return spawnWave(level, roster, "stronghold_boss", owner, immediateTarget);
   }

   @Nullable
   public static Mob spawnBossAt(ServerLevel level, Vec3 pos, float yaw, @Nullable UUID owner, @Nullable LivingEntity immediateTarget) {
      EntityDimensions dims = dimensionsFor("hage_stronghold_boss");
      Vec3 playerGround = immediateTarget == null ? null : SiteGround.groundOf(level, immediateTarget.position());
      Vec3 validated = SiteGround.nearReachable(level, pos, 4, dims, null, playerGround);
      if (validated == null) {
         validated = SiteGround.near(level, pos, 4, dims);
      }

      return validated != null && level.isPositionEntityTicking(BlockPos.containing(validated))
         ? spawnBossAtUnchecked(level, validated, yaw, owner, immediateTarget, "stronghold_boss")
         : null;
   }

   @Nullable
   public static Vec3 resolveSlotSpot(ServerLevel level, StrongholdEncounterRules.Slot slot, @Nullable Vec3 origin, @Nullable Vec3 playerGround) {
      Vec3 rawAnchor = SiteGround.anchor("hill_stronghold", slot.anchor());
      if (rawAnchor == null) {
         return null;
      } else {
         EntityDimensions dims = dimensionsFor(slot.kit());
         if (slot.zone() == StrongholdEncounterRules.Zone.TOWER) {
            return resolveTowerSpot(level, rawAnchor, dims, origin, playerGround);
         } else {
            Vec3 at = SiteGround.nearReachable(level, rawAnchor, 4, dims, origin, playerGround);
            if (at != null) {
               return at;
            } else {
               return origin == null ? null : SiteGround.nearReachable(level, origin, 6, dims, origin, playerGround);
            }
         }
      }
   }

   public static boolean isSpawnValid(ServerLevel level, Mob mob, Vec3 referenceOrigin) {
      if (mob != null && !mob.isRemoved() && mob.isAlive()) {
         Vec3 pos = mob.position();
         if (!hasSolidFloorAndHeadroom(level, pos, mob.getDimensions(mob.getPose()))) {
            return false;
         } else {
            return SiteGround.reachableOnFoot(level, referenceOrigin, pos) ? true : findReachableTowerLadderBase(level, pos, referenceOrigin, null) != null;
         }
      } else {
         return false;
      }
   }

   @Nullable
   private static Vec3 resolveTowerSpot(
      ServerLevel level, Vec3 towerAnchor, @Nullable EntityDimensions dims, @Nullable Vec3 gateOrigin, @Nullable Vec3 playerGround
   ) {
      Vec3 deck = SiteGround.near(level, towerAnchor, 2, dims);
      if (deck == null
         || !hasSolidFloorAndHeadroom(level, deck, dims)
         || gateOrigin != null && findReachableTowerLadderBase(level, deck, gateOrigin, playerGround) == null) {
         return gateOrigin == null ? null : SiteGround.nearReachable(level, gateOrigin, 6, dims, gateOrigin, playerGround);
      } else {
         return deck;
      }
   }

   @Nullable
   public static Vec3 findReachableTowerLadderBase(ServerLevel level, Vec3 deckPos, Vec3 gateOrigin, @Nullable Vec3 playerGround) {
      int tx = Mth.floor(deckPos.x);
      int ty = Mth.floor(deckPos.y);
      int tz = Mth.floor(deckPos.z);

      for (int r = 1; r <= 3; r++) {
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               if (Math.abs(dx) == r || Math.abs(dz) == r) {
                  int lx = tx + dx;
                  int lz = tz + dz;
                  int topY = ty - 1;
                  if (isLadder(level, lx, topY, lz) || isLadder(level, lx, ty, lz)) {
                     int bottomY = topY;

                     while (bottomY > ty - 12 && isLadder(level, lx, bottomY - 1, lz)) {
                        bottomY--;
                     }

                     int ladderBaseY = bottomY;
                     boolean valid = StrongholdEncounterRules.hasValidTowerLadder(
                        ty, ladderBaseY, y -> isLadder(level, lx, y, lz), () -> ladderBaseReachable(level, lx, ladderBaseY, lz, gateOrigin, playerGround)
                     );
                     if (valid) {
                        return new Vec3(lx + 0.5, ladderBaseY, lz + 0.5);
                     }
                  }
               }
            }
         }
      }

      return null;
   }

   private static boolean ladderBaseReachable(ServerLevel level, int lx, int ly, int lz, Vec3 gateOrigin, @Nullable Vec3 playerGround) {
      int[][] deltas = new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};

      for (int[] d : deltas) {
         Vec3 foot = new Vec3(lx + d[0] + 0.5, ly, lz + d[1] + 0.5);
         if (SiteGround.reachableOnFoot(level, gateOrigin, foot)
            && (playerGround == null || !(playerGround.subtract(foot).horizontalDistance() <= 56.0) || SiteGround.reachableOnFoot(level, playerGround, foot))) {
            return true;
         }
      }

      return false;
   }

   private static boolean isLadder(ServerLevel level, int x, int y, int z) {
      return level.getBlockState(new BlockPos(x, y, z)).getBlock() instanceof LadderBlock;
   }

   private static boolean hasSolidFloorAndHeadroom(ServerLevel level, Vec3 pos, @Nullable EntityDimensions dims) {
      BlockPos feet = BlockPos.containing(pos);
      BlockPos below = feet.below();
      BlockState state = level.getBlockState(feet);
      BlockState floor = level.getBlockState(below);
      VoxelShape in = state.getCollisionShape(level, feet);
      VoxelShape under = floor.getCollisionShape(level, below);
      if (in.isEmpty() ? !under.isEmpty() && !(under.max(Axis.Y) > 1.0) : !(in.max(Axis.Y) > 0.5)) {
         if (state.getFluidState().isEmpty() && floor.getFluidState().isEmpty() && level.getFluidState(feet.above()).isEmpty()) {
            AABB box = dims == null
               ? new AABB(pos.x - 0.3, pos.y + 0.01, pos.z - 0.3, pos.x + 0.3, pos.y + 1.8, pos.z + 0.3)
               : dims.makeBoundingBox(pos.x, pos.y, pos.z).setMinY(pos.y + 0.01);
            return !level.containsAnyLiquid(box) && level.noCollision(box);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   private static Mob spawnBossAtUnchecked(
      ServerLevel level, Vec3 spot, float yaw, @Nullable UUID owner, @Nullable LivingEntity immediateTarget, String groupId
   ) {
      Component name = Component.translatable("blockclover.prelude.enemy.hage_stronghold_boss");
      Mob boss = FighterKits.spawnEncounter(level, "hage_stronghold_boss", 9, spot, yaw, owner, "stronghold_boss", name, true, immediateTarget);
      if (boss == null) {
         return null;
      } else {
         FighterKits.setGroup(boss, groupId);
         return boss;
      }
   }

   @Nullable
   private static Vec3 resolveOrigin(ServerLevel level, String anchorName, @Nullable LivingEntity immediateTarget) {
      Vec3 anchor = SiteGround.anchor("hill_stronghold", anchorName);
      if (anchor != null) {
         Vec3 grounded = SiteGround.near(level, anchor, 3);
         return grounded != null ? grounded : anchor;
      } else {
         return immediateTarget == null ? null : SiteGround.groundOf(level, immediateTarget.position());
      }
   }

   private static Vec3 facingTarget(StrongholdEncounterRules.Slot slot, @Nullable Vec3 origin, @Nullable LivingEntity immediateTarget) {
      if (immediateTarget != null) {
         return immediateTarget.position();
      } else {
         if (slot.zone() == StrongholdEncounterRules.Zone.BOSS_HALL) {
            Vec3 door = SiteGround.anchor("hill_stronghold", "boss_door");
            if (door != null) {
               return door;
            }
         }

         return origin != null ? origin : Vec3.ZERO;
      }
   }

   private static float yawToward(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
   }

   @Nullable
   private static EntityDimensions dimensionsFor(String kit) {
      EntityDimensions base = FighterKits.dimensions(kit);
      if (base == null) {
         return null;
      } else {
         return "hage_stronghold_boss".equals(kit) && FighterLooks.look(kit) != null ? base.scale(1.12F) : base;
      }
   }
}
