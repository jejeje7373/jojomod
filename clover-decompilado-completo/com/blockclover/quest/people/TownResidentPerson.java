package com.blockclover.quest.people;

import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.TownResidentsData;
import com.blockclover.worldgen.map.CloverMapUpdates;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class TownResidentPerson extends CloverPerson {
   private static final double ARRIVAL_HORIZ_SQ = 1.3224999999999998;
   private static final double ARRIVAL_VERT = 2.5;
   private static final int SIDESTEP_STUCK_TICKS = 20;
   private static final int SKIP_STUCK_TICKS = 40;
   private static final int CHAT_GREET_TICKS = 20;
   private static final float TURN_DEGREES = 10.0F;
   private static final float CHAT_TURN_DEGREES = 14.0F;
   private final String townId;
   private final String slotId;
   @Nullable
   private final TownResidentsData.Route route;
   private final List<TownResidentsData.Sequence> sequences;
   private final double walkSpeedBps;
   private double cachedMoveSpeed;
   private double cachedJogSpeed;
   private double cachedSprintSpeed;
   private double cachedGentleSpeed;
   private String activePace = "walk";
   private int lastGaitChangeTick = -25;
   private int runTicksCompleted;
   private int sprintTicksCompleted;
   private int sequenceIndex;
   private List<Integer> itinerary;
   private int ordinal;
   private int cycle;
   private int sequenceSwitches;
   private int dwellLeft;
   private int dwellElapsed;
   private int stuckTicks;
   private int sidestepSign = 1;
   private int stopsReached;
   private double lastProgressX;
   private double lastProgressZ;
   private boolean hasTarget;
   private double targetX;
   private double targetY;
   private double targetZ;
   @Nullable
   private BlockPos targetBlock;
   private boolean hasSidestep;
   private double sidestepX;
   private double sidestepZ;
   private float restYaw;
   private boolean movingStopped;
   private int chatPartnerEntityId = -1;
   private int chatTicksLeft;
   private int chatDuration;
   private boolean chatSpeakFirst;
   private int chatCooldown;
   private int chatsCompleted;
   private boolean retiring;
   private int fadeTicksLeft;
   private int enterFadeTicks;
   private boolean emergedFromDoor;
   @Nullable
   private BlockPos closeDoorPos;
   private int closeDoorTicks;
   private String equippedPropId = "";
   private int choreTicksCompleted;

   private TownResidentPerson(
      ServerLevel level, String townId, String slotId, @Nullable TownResidentsData.Route route, float initialYaw, int startSequenceIndex, int startCycle
   ) {
      super((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), level);
      this.townId = townId;
      this.slotId = slotId;
      this.route = route;
      this.sequences = route == null ? List.of() : route.effectiveSequences();
      this.sequenceIndex = this.sequences.isEmpty() ? 0 : Math.floorMod(startSequenceIndex, this.sequences.size());
      this.cycle = Math.max(0, startCycle);
      this.itinerary = this.sequences.isEmpty() ? List.of() : TownResidentRules.sequenceItinerary(this.sequences.get(this.sequenceIndex));
      this.walkSpeedBps = route == null ? 0.0 : TownResidentRules.walkBlocksPerSecond(route.speed());
      this.restYaw = initialYaw;
   }

   @Nullable
   public static TownResidentPerson spawnDirect(
      ServerLevel level, String townId, String slotId, TownResidentsData.Route route, Vec3 pos, float yaw, String lookId
   ) {
      return spawn(level, new TownResidentRules.Slot(townId, slotId, "commoner", route, null), pos, yaw, lookId, 0, 0, 0);
   }

   @Nullable
   static TownResidentPerson spawn(
      ServerLevel level, TownResidentRules.Slot slot, Vec3 pos, float yaw, String lookId, int startSequenceIndex, int startOrdinal, int startCycle
   ) {
      TownResidentPerson person = new TownResidentPerson(level, slot.townId(), slot.id(), slot.route(), yaw, startSequenceIndex, startCycle);
      person.setNpc("");
      person.setLook(lookId);
      person.setTransientSpawn(true);
      person.setPersistenceRequired();
      person.setSilent(false);
      person.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.0);
      double attrSpeed = person.getAttributeValue(Attributes.MOVEMENT_SPEED);
      double routeSpeed = person.route == null ? 0.42 : person.route.speed();
      person.cachedMoveSpeed = FootworkRules.speed(person.walkSpeedBps, attrSpeed);
      person.cachedJogSpeed = FootworkRules.speed(TownResidentRules.paceBlocksPerSecond(routeSpeed, "jog"), attrSpeed);
      person.cachedSprintSpeed = FootworkRules.speed(TownResidentRules.paceBlocksPerSecond(routeSpeed, "sprint"), attrSpeed);
      person.cachedGentleSpeed = FootworkRules.speed(0.9, attrSpeed);
      person.snapTo(pos.x, pos.y, pos.z, yaw, 0.0F);
      person.face(yaw);
      person.lastProgressX = pos.x;
      person.lastProgressZ = pos.z;
      person.setFaded(true);
      person.enterFadeTicks = 4;
      person.chatCooldown = 15 + Math.floorMod(TownResidentRules.fnv1a(slot.id()), 35);
      if (!person.itinerary.isEmpty()) {
         person.ordinal = Math.floorMod(startOrdinal, person.itinerary.size());
         TownResidentsData.Stop stop = person.currentWaypoint();
         person.restYaw = stop.yaw();
         if (stop.hasDoor()) {
            person.emergedFromDoor = true;
            person.openDoorBriefly(level, stop.doorPos());
         }

         if (person.route != null && person.route.choreWorker() && !stop.hasDoor() && !stop.chore().isEmpty() && stop.dwellTicks() > 0) {
            person.dwellLeft = Math.min(80, stop.dwellTicks());
            person.setChore(stop.chore());
            person.setGait("walk");
            person.equipProp(stop.prop().isEmpty() ? person.route.carryProp() : stop.prop());
         } else {
            person.dwellLeft = 0;
            person.setChore("");
            person.equipProp(person.route == null ? "" : person.route.carryProp());
            person.advanceToNextWaypoint(level, false, true);
         }
      }

      return level.addFreshEntity(person) ? person : null;
   }

   public String townId() {
      return this.townId;
   }

   public String slotId() {
      return this.slotId;
   }

   public int currentSequenceIndex() {
      return this.sequenceIndex;
   }

   public int currentOrdinal() {
      return this.ordinal;
   }

   public int currentCycle() {
      return this.cycle;
   }

   public int sequenceSwitches() {
      return this.sequenceSwitches;
   }

   public int stopsReached() {
      return this.stopsReached;
   }

   public int chatsCompleted() {
      return this.chatsCompleted;
   }

   public boolean isDwelling() {
      return this.route == null || this.dwellLeft > 0;
   }

   public boolean isChatting() {
      return this.chatPartnerEntityId >= 0 && this.chatTicksLeft > 0;
   }

   public boolean isRetiring() {
      return this.retiring;
   }

   public boolean emergedFromDoor() {
      return this.emergedFromDoor;
   }

   public int choreTicksCompleted() {
      return this.choreTicksCompleted;
   }

   public String activePace() {
      return this.activePace;
   }

   public int runTicksCompleted() {
      return this.runTicksCompleted;
   }

   public int sprintTicksCompleted() {
      return this.sprintTicksCompleted;
   }

   public double routeBaseSpeed() {
      return this.route == null ? 0.0 : this.route.speed();
   }

   public boolean canChat() {
      return this.route != null
         && !this.retiring
         && !this.isChatting()
         && this.chatCooldown <= 0
         && this.chore().isEmpty()
         && this.dwellLeft <= 15
         && !TownResidentRules.isRunningPace(this.activePace);
   }

   @Override
   public boolean isPushable() {
      return false;
   }

   protected void pushEntities() {
   }

   @Override
   protected void doPush(Entity entity) {
   }

   void beginChat(TownResidentPerson partner, int durationTicks, boolean speakFirst) {
      this.chatPartnerEntityId = partner.getId();
      this.chatDuration = Math.max(40, durationTicks);
      this.chatTicksLeft = this.chatDuration;
      this.chatSpeakFirst = speakFirst;
      this.dwellLeft = 0;
      this.dwellElapsed = 0;
      this.hasSidestep = false;
      this.stuckTicks = 0;
      this.activePace = "walk";
      this.setGait("walk");
      this.setChore("");
      this.stopMoving();
      this.setTalkerId(partner.getId());
   }

   void endChat() {
      if (this.chatPartnerEntityId >= 0) {
         this.chatsCompleted++;
      }

      this.chatPartnerEntityId = -1;
      this.chatTicksLeft = 0;
      this.chatDuration = 0;
      this.chatCooldown = 220;
      this.lastGaitChangeTick = this.tickCount;
      if (this.talkerId() >= 0) {
         this.setTalkerId(-1);
      }
   }

   void retireWithFade() {
      if (!this.retiring) {
         this.retiring = true;
         this.fadeTicksLeft = 18;
         this.enterFadeTicks = 0;
         this.setChore("");
         this.endChat();
         this.stopMoving();
         this.setFaded(true);
      }
   }

   void face(float yaw) {
      this.setYRot(yaw);
      this.setYHeadRot(yaw);
      this.setYBodyRot(yaw);
   }

   @Override
   protected void registerGoals() {
   }

   @Override
   public boolean broadcastToPlayer(ServerPlayer player) {
      return TownResidentDirector.visibleTo(this, player) && super.broadcastToPlayer(player);
   }

   @Override
   protected void customServerAiStep(ServerLevel level) {
      if (!CloverMapUpdates.siteAvailable(level, this.blockPosition())) {
         this.discard();
      } else {
         super.customServerAiStep(level);
         if (this.closeDoorPos != null && --this.closeDoorTicks <= 0) {
            if (this.closeDoorSafely(level, this.closeDoorPos, false)) {
               this.closeDoorPos = null;
            } else {
               this.closeDoorTicks = 8;
            }
         }

         if (this.retiring) {
            this.stopMoving();
            if (--this.fadeTicksLeft <= 0) {
               if (this.closeDoorPos != null) {
                  this.closeDoorSafely(level, this.closeDoorPos, true);
                  this.closeDoorPos = null;
               }

               this.discard();
            }
         } else {
            if (this.enterFadeTicks > 0 && --this.enterFadeTicks == 0) {
               this.setFaded(false);
            }

            if (this.chatCooldown > 0) {
               this.chatCooldown--;
            }

            if (this.isChatting()) {
               this.stepChat(level);
            } else if (this.route == null || this.itinerary.size() <= 1) {
               this.faceRest();
            } else if (this.dwellLeft > 0) {
               this.dwellLeft--;
               this.dwellElapsed++;
               if (this.dwellElapsed == 4) {
                  this.setGait("walk");
               }

               if (!this.chore().isEmpty()) {
                  this.choreTicksCompleted++;
               }

               this.stopMoving();
               this.faceRest();
               if (this.dwellLeft == 0) {
                  this.dwellElapsed = 0;
                  this.setChore("");
                  this.equipProp(this.route.carryProp());
                  this.advanceToNextWaypoint(level, true, true);
               }
            } else {
               if (!this.hasTarget) {
                  this.advanceToNextWaypoint(level, this.ordinal == 0, true);
                  if (!this.hasTarget) {
                     this.dwellLeft = 10;
                     this.dwellElapsed = 0;
                     return;
                  }
               }

               double px = this.getX();
               double py = this.getY();
               double pz = this.getZ();
               if (this.hasSidestep) {
                  double sdx = this.sidestepX - px;
                  double sdz = this.sidestepZ - pz;
                  if (sdx * sdx + sdz * sdz <= 0.5625) {
                     this.hasSidestep = false;
                  }
               }

               double dx = this.targetX - px;
               double dz = this.targetZ - pz;
               double dy = Math.abs(this.targetY - py);
               if (dx * dx + dz * dz <= 1.3224999999999998 && dy <= 2.5) {
                  TownResidentsData.Stop arrived = this.currentWaypoint();
                  this.stopsReached++;
                  this.restYaw = arrived.yaw();
                  this.hasSidestep = false;
                  this.stuckTicks = 0;
                  this.lastProgressX = px;
                  this.lastProgressZ = pz;
                  if (arrived.dwellTicks() > 0) {
                     this.dwellLeft = arrived.dwellTicks();
                     this.dwellElapsed = 0;
                     this.hasTarget = false;
                     this.activePace = "walk";
                     this.setChore(arrived.chore());
                     String prop = !arrived.prop().isEmpty() ? arrived.prop() : (this.route == null ? "" : this.route.carryProp());
                     this.equipProp(prop);
                     this.stopMoving();
                     return;
                  }

                  this.setChore("");
                  this.equipProp(this.route == null ? "" : this.route.carryProp());
                  this.advanceToNextWaypoint(level, true, false);
                  if (!this.hasTarget) {
                     this.stopMoving();
                     return;
                  }
               }

               double pdx = px - this.lastProgressX;
               double pdz = pz - this.lastProgressZ;
               if (pdx * pdx + pdz * pdz > 0.03) {
                  this.lastProgressX = px;
                  this.lastProgressZ = pz;
                  this.stuckTicks = 0;
               } else {
                  this.stuckTicks++;
               }

               if (this.stuckTicks == 20 && !this.hasSidestep) {
                  this.tryLateralSidestep(level, px, py, pz);
               } else if (this.stuckTicks >= 40) {
                  this.stuckTicks = 0;
                  this.hasSidestep = false;
                  this.advanceToNextWaypoint(level, true, false);
                  return;
               }

               if ((this.tickCount & 7) == 0 && this.targetBlock != null && !level.isPositionEntityTicking(this.targetBlock)) {
                  this.stopMoving();
               } else {
                  double sx = this.hasSidestep ? this.sidestepX : this.targetX;
                  double sz = this.hasSidestep ? this.sidestepZ : this.targetZ;
                  this.movingStopped = false;
                  double moveSpeed = this.activeMoveSpeed();
                  if (this.stuckTicks == 0 && TownResidentRules.isRunningPace(this.activePace)) {
                     this.runTicksCompleted++;
                     if ("sprint".equals(this.activePace)) {
                        this.sprintTicksCompleted++;
                     }
                  }

                  this.getMoveControl().setWantedPosition(sx, py, sz, moveSpeed);
                  this.getLookControl().setLookAt(sx, this.getEyeY(), sz, 10.0F, this.getMaxHeadXRot());
                  if (this.horizontalCollision) {
                     double hdx = sx - px;
                     double hdz = sz - pz;
                     double lenSq = hdx * hdx + hdz * hdz;
                     if (lenSq > 1.0E-4) {
                        double len = Math.sqrt(lenSq);
                        double nx = hdx / len;
                        double nz = hdz / len;
                        BlockPos nearAhead = BlockPos.containing(px + nx * 0.55, py + 0.5, pz + nz * 0.55);
                        BlockPos farAhead = BlockPos.containing(px + nx * 0.9, py + 0.5, pz + nz * 0.9);
                        if (this.tryOpenBlockingDoor(level, nearAhead)
                           || !farAhead.equals(nearAhead) && this.tryOpenBlockingDoor(level, farAhead)
                           || this.tryOpenBlockingDoor(level, nearAhead.above())) {
                           return;
                        }

                        if (this.onGround()) {
                           double ax = nx * 0.85;
                           double az = nz * 0.85;
                           if (!level.noCollision(this, this.getBoundingBox().deflate(0.1, 0.0, 0.1).move(ax, 0.6, az))
                              && level.noCollision(this, this.getBoundingBox().deflate(0.1, 0.0, 0.1).move(ax, 1.15, az))) {
                              this.getJumpControl().jump();
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void stepChat(ServerLevel level) {
      if (level.getEntity(this.chatPartnerEntityId) instanceof TownResidentPerson partner
         && !partner.isRemoved()
         && !partner.isRetiring()
         && partner.isChatting()
         && !(this.distanceToSqr(partner) > 27.040000000000003)) {
         this.chatTicksLeft--;
         if (this.chatTicksLeft <= 0) {
            this.endChat();
         } else {
            double dx = partner.getX() - this.getX();
            double dz = partner.getZ() - this.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq > 1.0E-4 && distSq < 1.8225000000000002) {
               double inv = 0.45 / Math.sqrt(distSq);
               this.movingStopped = false;
               this.getMoveControl().setWantedPosition(this.getX() - dx * inv, this.getY(), this.getZ() - dz * inv, this.cachedGentleSpeed);
            } else {
               this.stopMoving();
            }

            this.getLookControl().setLookAt(partner.getX(), partner.getEyeY(), partner.getZ(), 14.0F, this.getMaxHeadXRot());
            float targetYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
            float bodyDelta = Mth.wrapDegrees(targetYaw - this.yBodyRot);
            if (Math.abs(bodyDelta) > 6.0F) {
               this.setYBodyRot(this.yBodyRot + Mth.clamp(bodyDelta, -14.0F, 14.0F));
            }

            int elapsed = this.chatDuration - this.chatTicksLeft;
            boolean inOpeningGreet = elapsed < 20;
            boolean firstHalf = this.chatTicksLeft > this.chatDuration / 2;
            boolean shouldTalk = inOpeningGreet || (this.chatSpeakFirst ? firstHalf : !firstHalf);
            int desiredTalker = shouldTalk ? partner.getId() : -1;
            if (this.talkerId() != desiredTalker) {
               this.setTalkerId(desiredTalker);
            }
         }
      } else {
         this.endChat();
      }
   }

   private void tryLateralSidestep(ServerLevel level, double px, double py, double pz) {
      double dx = this.targetX - px;
      double dz = this.targetZ - pz;
      double lenSq = dx * dx + dz * dz;
      if (!(lenSq < 1.0E-4)) {
         double inv = 1.0 / Math.sqrt(lenSq);
         double nx = dx * inv;
         double nz = dz * inv;

         for (int attempt = 0; attempt < 2; attempt++) {
            int sign = attempt == 0 ? this.sidestepSign : -this.sidestepSign;
            double ox = (-nz * sign + nx * 0.5) * 1.35;
            double oz = (nx * sign + nz * 0.5) * 1.35;
            double cx = px + ox;
            double cz = pz + oz;
            if (level.isPositionEntityTicking(BlockPos.containing(cx, py, cz)) && level.noCollision(this, this.getBoundingBox().move(ox, 0.1, oz))) {
               this.hasSidestep = true;
               this.sidestepX = cx;
               this.sidestepZ = cz;
               this.sidestepSign = -this.sidestepSign;
               return;
            }
         }
      }
   }

   private void advanceToNextWaypoint(ServerLevel level, boolean allowSequenceRotation, boolean fromStandstill) {
      if (this.route != null && !this.itinerary.isEmpty()) {
         int size = this.itinerary.size();
         int next = TownResidentRules.nextOrdinal(this.ordinal, size);
         if (allowSequenceRotation && this.ordinal == 0 && this.stopsReached > 0 && this.sequences.size() > 1) {
            int hour = QuestServiceRules.hour(level.getDefaultClockTime());
            this.cycle++;
            int nextSeq = TownResidentRules.selectNextSequence(this.route, hour, this.cycle, this.sequenceIndex);
            if (nextSeq != this.sequenceIndex) {
               this.sequenceIndex = nextSeq;
               this.sequenceSwitches++;
               this.itinerary = TownResidentRules.sequenceItinerary(this.sequences.get(this.sequenceIndex));
               size = this.itinerary.size();
               next = size > 1 ? 1 : 0;
            }
         }

         List<TownResidentsData.Stop> waypoints = this.sequences.get(this.sequenceIndex).waypoints();

         for (int tries = 0; tries < size; tries++) {
            int candidate = Math.floorMod(next + tries, size);
            TownResidentsData.Stop wp = waypoints.get(this.itinerary.get(candidate));
            BlockPos pos = wp.at();
            if (level.isPositionEntityTicking(pos)) {
               this.ordinal = candidate;
               this.hasTarget = true;
               this.targetX = pos.getX() + 0.5;
               this.targetY = pos.getY();
               this.targetZ = pos.getZ() + 0.5;
               this.targetBlock = pos;
               this.applySegmentPace(wp.pace().isEmpty() ? "walk" : wp.pace(), fromStandstill);
               this.lastProgressX = this.getX();
               this.lastProgressZ = this.getZ();
               return;
            }
         }

         this.hasTarget = false;
         this.targetBlock = null;
         this.activePace = "walk";
         this.setGait("walk");
      } else {
         this.hasTarget = false;
         this.targetBlock = null;
      }
   }

   private void applySegmentPace(String desiredPace, boolean fromStandstill) {
      if (fromStandstill) {
         this.lastGaitChangeTick = this.tickCount;
         this.activePace = desiredPace;
         this.setGait(this.activePace);
      } else if (desiredPace.equals(this.activePace)) {
         this.setGait(this.activePace);
      } else if (this.tickCount - this.lastGaitChangeTick >= 25) {
         this.activePace = desiredPace;
         this.lastGaitChangeTick = this.tickCount;
         this.setGait(this.activePace);
      }
   }

   private TownResidentsData.Stop currentWaypoint() {
      return this.sequences.get(this.sequenceIndex).waypoints().get(this.itinerary.get(Math.floorMod(this.ordinal, this.itinerary.size())));
   }

   private void stopMoving() {
      if (!this.movingStopped) {
         this.movingStopped = true;
         this.getNavigation().stop();
         this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
      }
   }

   private boolean tryOpenBlockingDoor(ServerLevel level, BlockPos pos) {
      if (!level.isPositionEntityTicking(pos)) {
         return false;
      } else {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && !door.isOpen(state)) {
            BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (!level.hasNeighborSignal(lower) && !level.hasNeighborSignal(lower.above())) {
               this.openDoorBriefly(level, lower);
               return true;
            } else {
               return false;
            }
         } else if (state.getBlock() instanceof CloverWideDoorBlock wide && !CloverWideDoorBlock.isOpen(state)) {
            BlockPos midBot = wide.canonicalBottom(pos, state);
            if (CloverWideDoorBlock.hasNeighborSignal(level, midBot, (Direction)state.getValue(CloverWideDoorBlock.FACING))) {
               return false;
            } else {
               this.openDoorBriefly(level, midBot);
               return true;
            }
         } else {
            return false;
         }
      }
   }

   public void openDoorBriefly(ServerLevel level, BlockPos pos) {
      if (level.isPositionEntityTicking(pos)) {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && !door.isOpen(state)) {
            BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable();
            BlockState lowerState = lower.equals(pos) ? state : level.getBlockState(lower);
            if (lowerState.getBlock() instanceof DoorBlock lowerDoor && !lowerDoor.isOpen(lowerState)) {
               if (this.closeDoorPos != null && !this.closeDoorPos.equals(lower)) {
                  this.closeDoorSafely(level, this.closeDoorPos, true);
               }

               lowerDoor.setOpen(this, level, lowerState, lower, true);
               this.closeDoorPos = lower;
               this.closeDoorTicks = 24;
            }
         } else if (state.getBlock() instanceof CloverWideDoorBlock wide && !CloverWideDoorBlock.isOpen(state)) {
            BlockPos midBot = wide.canonicalBottom(pos, state);
            BlockState midState = level.getBlockState(midBot);
            if (midState.is(wide) && !CloverWideDoorBlock.isOpen(midState)) {
               if (this.closeDoorPos != null && !this.closeDoorPos.equals(midBot)) {
                  this.closeDoorSafely(level, this.closeDoorPos, true);
               }

               if (wide.setOpen(this, level, midState, midBot, true)) {
                  this.closeDoorPos = midBot;
                  this.closeDoorTicks = 24;
               }
            }
         }
      }
   }

   private boolean closeDoorSafely(ServerLevel level, BlockPos pos, boolean forceNow) {
      if (!level.isPositionEntityTicking(pos)) {
         return true;
      } else {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && door.isOpen(state)) {
            if (CloverAutoDoors.residentHandsOver(level, pos)) {
               return true;
            }

            if (!forceNow
               && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).expandTowards(0.0, 1.0, 0.0), e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
               return false;
            }

            door.setOpen(this, level, state, pos, false);
         } else if (state.getBlock() instanceof CloverWideDoorBlock wide && CloverWideDoorBlock.isOpen(state)) {
            if (CloverAutoDoors.residentHandsOver(level, pos)) {
               return true;
            }

            Direction facing = (Direction)state.getValue(CloverWideDoorBlock.FACING);
            if (!forceNow && !CloverAutoDoors.wideDoorwayClear(level, pos, facing)) {
               return false;
            }

            wide.setOpen(this, level, state, pos, false);
         }

         return true;
      }
   }

   private double activeMoveSpeed() {
      if ("sprint".equals(this.activePace)) {
         return this.cachedSprintSpeed;
      } else {
         return "jog".equals(this.activePace) ? this.cachedJogSpeed : this.cachedMoveSpeed;
      }
   }

   private void equipProp(@Nullable String propId) {
      String next = propId == null ? "" : propId;
      if (!next.equals(this.equippedPropId)) {
         this.equippedPropId = next;
         if (next.isEmpty()) {
            this.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         } else {
            Identifier id = next.indexOf(58) >= 0 ? Identifier.tryParse(next) : Identifier.tryBuild("blockclover", next);
            if (id != null && "blockclover".equals(id.getNamespace())) {
               Item item = (Item)BuiltInRegistries.ITEM.getValue(id);
               this.setItemInHand(InteractionHand.MAIN_HAND, item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
            } else {
               this.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
         }
      }
   }

   private void faceRest() {
      if (!Float.isNaN(this.restYaw) && Math.abs(Mth.wrapDegrees(this.restYaw - this.yHeadRot)) > 2.0F) {
         double rad = Math.toRadians(this.restYaw);
         this.getLookControl().setLookAt(this.getX() - Math.sin(rad) * 4.0, this.getEyeY(), this.getZ() + Math.cos(rad) * 4.0, 10.0F, this.getMaxHeadXRot());
      }
   }
}
