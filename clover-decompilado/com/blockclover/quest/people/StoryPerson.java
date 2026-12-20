package com.blockclover.quest.people;

import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.SiteGround;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class StoryPerson extends CloverPerson {
   private static final int SEARCH = 4;
   private static final double WALK_AWAY_MIN = 6.0;
   private static final int STALL_TICKS = 10;
   private static final float TURN = 9.0F;
   private static final int COME_TICKS = 4;
   private static final int WALK_AWAY_TICKS = 46;
   private static final int FADE_TICKS = 18;
   private static final int TALK_TICKS = 100;
   private final Set<UUID> viewers;
   @Nullable
   ServerPlayer talker;
   float rest = Float.NaN;
   @Nullable
   private Vec3 runTo;
   private double runSpeed;
   @Nullable
   private Vec3 walkAwayTo;
   private Vec3 awayDir = Vec3.ZERO;
   private Vec3 stallAt = Vec3.ZERO;
   private int awayTry;
   private int stallTick;
   private final Map<UUID, Integer> coming = new HashMap<>();
   private final Map<UUID, Integer> leaving = new HashMap<>();
   private final boolean plain;
   private boolean retired;
   private int talkedAt = -100;

   private StoryPerson(ServerLevel level, Set<UUID> viewers, boolean plain) {
      super((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), level);
      this.viewers = viewers;
      this.plain = plain;
   }

   @Override
   protected void registerGoals() {
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 6.0F) {
         {
            Objects.requireNonNull(StoryPerson.this);
         }

         public boolean canUse() {
            return StoryPerson.this.talker == null && super.canUse() && StoryPerson.this.withinFrontArc(this.lookAt);
         }

         public boolean canContinueToUse() {
            return StoryPerson.this.talker == null && super.canContinueToUse() && StoryPerson.this.withinFrontArc(this.lookAt);
         }
      });
   }

   private boolean withinFrontArc(@Nullable Entity target) {
      return target != null && withinFrontArc(this.rest, target.getX() - this.getX(), target.getZ() - this.getZ());
   }

   static boolean withinFrontArc(float restYaw, double dx, double dz) {
      return !Float.isNaN(restYaw) && !(dx * dx + dz * dz < 1.0E-4) ? Math.abs(Mth.wrapDegrees(yawTo(dx, dz) - restYaw)) <= 65.0F : true;
   }

   @Override
   protected void tickHeadTurn(float yBodyRotTarget) {
      if (this.level().isClientSide() || !(this.position().subtract(this.xo, this.yo, this.zo).horizontalDistanceSqr() < 1.0E-4)) {
         super.tickHeadTurn(yBodyRotTarget);
      }
   }

   @Nullable
   static StoryPerson spawn(ServerLevel level, String npc, Vec3 at, float yaw, Set<UUID> viewers, boolean unseen) {
      return spawn(level, npc, at, yaw, viewers, unseen, unseen);
   }

   @Nullable
   static StoryPerson spawn(ServerLevel level, String npc, Vec3 at, float yaw, Set<UUID> viewers, boolean unseen, boolean plain) {
      StoryPerson person = new StoryPerson(level, viewers, plain);
      person.setNpc(npc);
      person.setTransientSpawn(true);
      person.setPersistenceRequired();
      person.setSilent(true);
      person.setInvisible(unseen);
      person.snapTo(at.x, at.y, at.z, yaw, 0.0F);
      person.face(yaw);
      person.hideFromNew();
      return level.addFreshEntity(person) ? person : null;
   }

   public void startSeenByPlayer(ServerPlayer player) {
      super.startSeenByPlayer(player);
      if (!this.plain && PeopleDirector.sees(player, this.position())) {
         this.coming.put(player.getUUID(), 4);
      } else {
         this.show(player, true);
      }
   }

   void leave(ServerPlayer player) {
      if (PeopleDirector.sees(player, this.position())) {
         this.leaveAfterTalk(player);
      } else {
         this.coming.remove(player.getUUID());
      }
   }

   void leaveAfterTalk(ServerPlayer player) {
      this.coming.remove(player.getUUID());
      if (this.talker == player) {
         this.talker = null;
      }

      if (!this.leaving.containsKey(player.getUUID())) {
         boolean solo = this.viewers.isEmpty() || this.viewers.size() == 1 && this.viewers.contains(player.getUUID());
         if (solo && this.level() instanceof ServerLevel serverLevel) {
            Vec3 away = this.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
            away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0.0F, this.getYRot()) : away.normalize();
            this.awayDir = away;
            this.awayTry = 0;
            this.stallAt = this.position();
            this.stallTick = this.tickCount;
            Vec3 goal = this.walkAwayGoal(serverLevel, away, 0);
            this.walkAwayTo = goal;
            this.rest = Float.NaN;
            this.getNavigation().moveTo(goal.x, goal.y, goal.z, 0.8);
            this.leaving.put(player.getUUID(), 64);
         } else {
            this.leaving.put(player.getUUID(), 19);
         }
      }
   }

   private Vec3 walkAwayGoal(ServerLevel level, Vec3 away, int skip) {
      int found = 0;

      for (double reach : new double[]{8.0, 12.0, 6.0}) {
         for (int turn : new int[]{0, 40, -40, 80, -80, 120, -120}) {
            Vec3 goal = SiteGround.near(level, this.position().add(away.yRot((float)Math.toRadians(turn)).scale(reach)), 4);
            if (goal != null && !(goal.distanceToSqr(this.position()) < 36.0)) {
               Path path = this.getNavigation().createPath(BlockPos.containing(goal), 1);
               if (path != null && path.canReach() && path.getTarget().distToCenterSqr(this.position()) >= 36.0 && found++ == skip) {
                  return goal;
               }
            }
         }
      }

      return this.position().add(away.scale(8.0));
   }

   private void walkAwayStep(ServerLevel level) {
      if (this.tickCount - this.stallTick >= 10) {
         if (this.stallAt.distanceToSqr(this.position()) < 0.09 && this.position().distanceToSqr(this.walkAwayTo) > 1.0 && this.awayTry < 6) {
            this.walkAwayTo = this.walkAwayGoal(level, this.awayDir, ++this.awayTry);
            this.getNavigation().stop();
         }

         this.stallAt = this.position();
         this.stallTick = this.tickCount;
      }

      if (this.position().distanceToSqr(this.walkAwayTo) > 1.0 && this.getNavigation().isDone()) {
         this.getNavigation().moveTo(this.walkAwayTo.x, this.walkAwayTo.y, this.walkAwayTo.z, 0.8);
      }
   }

   void stay(ServerPlayer player) {
      if (this.leaving.remove(player.getUUID()) != null) {
         if (this.leaving.isEmpty()) {
            this.walkAwayTo = null;
            this.getNavigation().stop();
         }

         this.show(player, true);
      }
   }

   boolean leaves(ServerPlayer player) {
      return this.leaving.containsKey(player.getUUID());
   }

   void retire() {
      this.retired = true;
      if (this.leaving.isEmpty()) {
         this.discard();
      }
   }

   boolean justTalked() {
      return this.tickCount - this.talkedAt < 100;
   }

   private void fadeTick(ServerLevel level) {
      this.coming.entrySet().removeIf(e -> {
         ServerPlayer player = level.getServer().getPlayerList().getPlayer(e.getKey());
         if (player != null && e.getValue() == 1) {
            this.show(player, true);
         }

         return e.setValue(e.getValue() - 1) <= 1;
      });
      List<ServerPlayer> gone = new ArrayList<>();
      this.leaving.entrySet().removeIf(e -> {
         ServerPlayer player = level.getServer().getPlayerList().getPlayer(e.getKey());
         int left = e.setValue(e.getValue() - 1) - 1;
         if (player != null && left == 18) {
            this.show(player, false);
         }

         if (player != null && left <= 0) {
            gone.add(player);
         }

         return left <= 0;
      });
      if (this.leaving.isEmpty()) {
         this.walkAwayTo = null;
      }

      gone.forEach(level.getChunkSource()::move);
      if (this.retired && this.leaving.isEmpty()) {
         this.discard();
      }
   }

   void face(float yaw) {
      this.setYRot(yaw);
      this.setYHeadRot(yaw);
      this.setYBodyRot(yaw);
   }

   static float stepYaw(float current, float target, float maxStep) {
      float delta = Mth.wrapDegrees(target - current);
      return Math.abs(delta) <= 0.5F ? current : Mth.wrapDegrees(current + Mth.clamp(delta, -maxStep, maxStep));
   }

   static float yawTo(double dx, double dz) {
      return (float)Math.toDegrees(Math.atan2(-dx, dz));
   }

   private void turnBodyToward(float targetYaw) {
      this.setYBodyRot(stepYaw(this.yBodyRot, targetYaw, 9.0F));
      this.setYRot(stepYaw(this.getYRot(), targetYaw, 9.0F));
   }

   void run(@Nullable Vec3 to, double pace) {
      this.runTo = to;
      this.runSpeed = Math.sqrt(pace / 44.0) / this.getAttributeValue(Attributes.MOVEMENT_SPEED);
      this.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(to == null ? 0.6 : 1.0);
   }

   private void runStep(ServerLevel level) {
      this.getMoveControl().setWantedPosition(this.runTo.x, this.getY(), this.runTo.z, this.runSpeed);
      this.getLookControl().setLookAt(this.runTo.x, this.getEyeY(), this.runTo.z, 30.0F, 30.0F);
      Vec3 ahead = this.runTo.subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize().scale(0.9);
      if (this.onGround()
         && !level.noCollision(this, this.getBoundingBox().deflate(0.1, 0.0, 0.1).move(ahead.x, 0.6, ahead.z))
         && level.noCollision(this, this.getBoundingBox().deflate(0.1, 0.0, 0.1).move(ahead.x, 1.1, ahead.z))) {
         this.getJumpControl().jump();
      }
   }

   @Override
   protected void customServerAiStep(ServerLevel level) {
      super.customServerAiStep(level);
      this.fadeTick(level);
      if (this.talker != null) {
         this.talkedAt = this.tickCount;
      }

      this.setTalkerId(this.talker != null && !this.talker.isRemoved() ? this.talker.getId() : -1);
      if (this.runTo != null) {
         this.runStep(level);
      } else if (this.walkAwayTo != null && !this.leaving.isEmpty()) {
         this.walkAwayStep(level);
      } else if (this.talker != null && !this.talker.isRemoved()) {
         this.getNavigation().stop();
         this.getLookControl().setLookAt(this.talker, 9.0F, this.getMaxHeadXRot());
         double dx = this.talker.getX() - this.getX();
         double dz = this.talker.getZ() - this.getZ();
         if (dx * dx + dz * dz > 1.0E-4) {
            this.turnBodyToward(yawTo(dx, dz));
         }
      } else if (!Float.isNaN(this.rest)
         && !this.getLookControl().isLookingAtTarget()
         && this.getNavigation().isDone()
         && (Math.abs(Mth.wrapDegrees(this.rest - this.yHeadRot)) > 2.0F || Math.abs(Mth.wrapDegrees(this.rest - this.yBodyRot)) > 2.0F)) {
         Vec3 ahead = this.getEyePosition().add(Vec3.directionFromRotation(0.0F, this.rest).scale(4.0));
         this.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 9.0F, this.getMaxHeadXRot());
         this.turnBodyToward(this.rest);
      }

      for (Mob mob : level.getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(0.2), m -> m instanceof CloverFighter f && f.brain() != null)) {
         Vec3 off = mob.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
         double in = this.getBbWidth() / 2.0F + mob.getBbWidth() / 2.0F + 0.1 - off.horizontalDistance();
         off = off.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0.0F, this.getYRot()) : off.normalize();
         if (in > 0.0) {
            mob.move(MoverType.SELF, off.scale(in));
         }
      }
   }

   @Override
   public boolean broadcastToPlayer(ServerPlayer player) {
      return this.viewers.contains(player.getUUID()) || this.leaves(player);
   }

   protected void updateInvisibilityStatus() {
   }

   static Vec3 ground(ServerLevel level, Vec3 near) {
      Vec3 found = SiteGround.near(level, near, 4);
      if (found == null) {
         int x = Mth.floor(near.x);
         int z = Mth.floor(near.z);
         if (level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            int surface = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            found = SiteGround.near(level, new Vec3(near.x, surface, near.z), 4);
         }
      }

      return found == null ? near : found;
   }
}
