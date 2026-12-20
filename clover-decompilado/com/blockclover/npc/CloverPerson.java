package com.blockclover.npc;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightPackets;
import com.blockclover.magic.BookBearer;
import com.blockclover.relic.place.VaultBoundary;
import com.blockclover.worldevent.WitchFlight;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class CloverPerson extends PathfinderMob implements CloverFighter, BookBearer {
   private static final EntityDataAccessor<String> NPC = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Boolean> FADED = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> TALKER = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<String> CHORE = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<String> GAIT = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Long> REVCHI_CHAIN = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Integer> REVCHI_BOUND = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> WITCH_LANE = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Long> WITCH_FLIGHT = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Long> WITCH_CAST = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<BlockPos> WITCH_TARGET = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.BLOCK_POS);
   private static final EntityDataAccessor<BlockPos> WITCH_ORIGIN = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.BLOCK_POS);
   private static final EntityDataAccessor<Long> WITCH_HOLD = SynchedEntityData.defineId(CloverPerson.class, EntityDataSerializers.LONG);
   @Nullable
   private FighterBrain fighter;
   private boolean witchMounted;
   private boolean transientSpawn;
   @Nullable
   private UUID storyOwner;
   @Nullable
   private VaultBoundary rotunda;

   public void setWitchFlight(int lane, long startGameTime) {
      this.entityData.set(WITCH_LANE, lane);
      this.entityData.set(WITCH_FLIGHT, startGameTime);
      this.entityData.set(WITCH_HOLD, -1L);
      this.witchMounted = startGameTime >= 0L && WitchFlight.sample(lane, this.witchFlightAge(this.level().getGameTime())).mounted();
   }

   public boolean witchMounted() {
      return this.witchMounted;
   }

   public void setWitchMounted(boolean mounted) {
      this.witchMounted = mounted;
   }

   public void holdWitchFlight(long now, int ticks) {
      if (this.witchFlightStart() >= 0L) {
         if ((Long)this.entityData.get(WITCH_HOLD) >= 0L) {
            this.entityData.set(WITCH_FLIGHT, now - Math.round(this.witchFlightAge(now)));
         }

         this.entityData.set(WITCH_HOLD, ticks > 0 ? now << 16 | Math.min(ticks, 65535) : -1L);
      }
   }

   public void endWitchFlightHold(long now) {
      long hold = (Long)this.entityData.get(WITCH_HOLD);
      if (hold >= 0L && now < (hold >> 16) + (hold & 65535L)) {
         this.entityData.set(WITCH_HOLD, hold >> 16 << 16 | Math.max(0L, now - (hold >> 16)));
      }
   }

   public double witchFlightAge(double now) {
      long hold = (Long)this.entityData.get(WITCH_HOLD);
      return WitchFlight.age(now, this.witchFlightStart(), hold < 0L ? -1L : hold >> 16, hold < 0L ? 0 : (int)(hold & 65535L));
   }

   @Override
   public boolean bearsGrimoire(String grimoire) {
      return this.witchFlightStart() < 0L;
   }

   public int witchLane() {
      return (Integer)this.entityData.get(WITCH_LANE);
   }

   public long witchFlightStart() {
      return (Long)this.entityData.get(WITCH_FLIGHT);
   }

   public void setWitchCast(long startGameTime, BlockPos target, boolean thread) {
      this.entityData.set(WITCH_TARGET, target.immutable());
      if (startGameTime >= 0L) {
         this.markWitchLaunch();
      }

      this.entityData.set(WITCH_CAST, startGameTime < 0L ? -1L : startGameTime << 1 | (thread ? 1 : 0));
   }

   public void markWitchLaunch() {
      BlockPos target = this.witchTarget();
      this.entityData
         .set(
            WITCH_ORIGIN, BlockPos.containing((this.getX() - target.getX()) * 16.0, (this.getY() - target.getY()) * 16.0, (this.getZ() - target.getZ()) * 16.0)
         );
   }

   public long witchCastStart() {
      return (Long)this.entityData.get(WITCH_CAST) >> 1;
   }

   public boolean witchThread() {
      return ((Long)this.entityData.get(WITCH_CAST) & 1L) != 0L;
   }

   public BlockPos witchTarget() {
      return (BlockPos)this.entityData.get(WITCH_TARGET);
   }

   public BlockPos witchOrigin16() {
      return (BlockPos)this.entityData.get(WITCH_ORIGIN);
   }

   public void setRevchiChainState(long castStart, int spentMask, int boundEntityId) {
      this.entityData.set(REVCHI_CHAIN, castStart << 5 | spentMask & 31);
      this.entityData.set(REVCHI_BOUND, boundEntityId);
   }

   public int revchiSpentMask(long castStart) {
      long state = (Long)this.entityData.get(REVCHI_CHAIN);
      return state >= 0L && state >>> 5 == castStart ? (int)(state & 31L) : -1;
   }

   public int revchiBoundEntityId() {
      return (Integer)this.entityData.get(REVCHI_BOUND);
   }

   @Nullable
   @Override
   public UUID storyOwner() {
      return this.storyOwner;
   }

   @Override
   public void setStoryOwner(@Nullable UUID owner) {
      this.storyOwner = owner;
   }

   public boolean broadcastToPlayer(ServerPlayer player) {
      return (this.storyOwner == null || this.storyOwner.equals(player.getUUID()) || !FightGroups.isPublic(this) && FightGroups.canTrack(player, this))
         && super.broadcastToPlayer(player);
   }

   public CloverPerson(EntityType<? extends CloverPerson> type, Level level) {
      super(type, level);
   }

   public void setRotunda(@Nullable VaultBoundary boundary) {
      this.rotunda = boundary;
   }

   public void setPos(double x, double y, double z) {
      if (this.rotunda == null) {
         super.setPos(x, y, z);
      } else {
         Vec3 p = this.rotunda.constrain(x, y, z, this.getBbWidth());
         if (p.x != x || p.y != y || p.z != z) {
            Vec3 v = this.getDeltaMovement();
            this.setDeltaMovement((x - p.x) * v.x > 0.0 ? 0.0 : v.x, (y - p.y) * v.y > 0.0 ? 0.0 : v.y, (z - p.z) * v.z > 0.0 ? 0.0 : v.z);
         }

         super.setPos(p.x, p.y, p.z);
      }
   }

   public static Builder attributes() {
      return PathfinderMob.createMobAttributes()
         .add(Attributes.MAX_HEALTH, 20.0)
         .add(Attributes.MOVEMENT_SPEED, 0.3)
         .add(Attributes.ATTACK_DAMAGE, 1.0)
         .add(Attributes.FOLLOW_RANGE, 32.0);
   }

   protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(NPC, "");
      builder.define(LOOK, "commoner");
      builder.define(FADED, false);
      builder.define(TALKER, -1);
      builder.define(CHORE, "");
      builder.define(GAIT, "");
      builder.define(REVCHI_CHAIN, -1L);
      builder.define(REVCHI_BOUND, -1);
      builder.define(WITCH_LANE, 0);
      builder.define(WITCH_FLIGHT, -1L);
      builder.define(WITCH_CAST, -1L);
      builder.define(WITCH_TARGET, BlockPos.ZERO);
      builder.define(WITCH_ORIGIN, BlockPos.ZERO);
      builder.define(WITCH_HOLD, -1L);
   }

   public boolean faded() {
      return (Boolean)this.entityData.get(FADED);
   }

   public void setFaded(boolean faded) {
      this.entityData.set(FADED, faded);
   }

   public int talkerId() {
      return (Integer)this.entityData.get(TALKER);
   }

   public void setTalkerId(int id) {
      this.entityData.set(TALKER, id);
   }

   public String chore() {
      return (String)this.entityData.get(CHORE);
   }

   public void setChore(@Nullable String chore) {
      String next = chore == null ? "" : chore;
      if (!next.equals(this.entityData.get(CHORE))) {
         this.entityData.set(CHORE, next);
      }
   }

   public String gait() {
      return (String)this.entityData.get(GAIT);
   }

   public void setGait(@Nullable String gait) {
      String next = gait == null ? "" : gait;
      if (!next.equals(this.entityData.get(GAIT))) {
         this.entityData.set(GAIT, next);
      }
   }

   protected void hideFromNew() {
      this.entityData.set(FADED, true);
      this.entityData.packDirty();
   }

   protected void show(ServerPlayer viewer, boolean shown) {
      FightPackets.send(viewer, new ClientboundSetEntityDataPacket(this.getId(), List.of(DataValue.create(FADED, !shown))));
   }

   public boolean isPickable() {
      return (!this.level().isClientSide() || !this.faded()) && super.isPickable();
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 6.0F) {
         {
            Objects.requireNonNull(CloverPerson.this);
         }

         public boolean canUse() {
            return CloverPerson.this.brain() == null && super.canUse();
         }

         public boolean canContinueToUse() {
            return CloverPerson.this.brain() == null && super.canContinueToUse();
         }
      });
      this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.6) {
         {
            Objects.requireNonNull(CloverPerson.this);
         }

         public boolean canUse() {
            return CloverPerson.this.brain() == null && CloverPerson.this.hasHome() && super.canUse();
         }

         public boolean canContinueToUse() {
            return CloverPerson.this.brain() == null && super.canContinueToUse();
         }
      });
   }

   public String npcId() {
      return (String)this.entityData.get(NPC);
   }

   public void setNpc(String npcId) {
      this.entityData.set(NPC, npcId);
      if (NpcLooks.has(npcId)) {
         this.setLook(npcId);
      }
   }

   public String look() {
      return (String)this.entityData.get(LOOK);
   }

   public void setLook(String look) {
      this.entityData.set(LOOK, look);
      this.getAttribute(Attributes.SCALE).setBaseValue(NpcLooks.get(look).scale());
   }

   public CloverAppearance appearance() {
      return NpcLooks.get(this.look()).appearance();
   }

   protected Component getTypeName() {
      return CloverFighter.name(this.npcId(), super.getTypeName());
   }

   @Nullable
   @Override
   public FighterBrain brain() {
      return this.fighter;
   }

   @Override
   public void setBrain(@Nullable FighterBrain brain) {
      if (this.fighter != null) {
         this.fighter.stop();
      }

      this.fighter = brain;
      if (brain == null) {
         this.witchMounted = false;
      }

      this.getNavigation().stop();
   }

   protected void customServerAiStep(ServerLevel level) {
      if (this.fighter != null) {
         this.fighter.tick();
      }
   }

   protected void tickHeadTurn(float yBodyRotTarget) {
      if (this.level().isClientSide()
         && this.isSilent()
         && this.fighter == null
         && !this.isNoAi()
         && !this.npcId().startsWith("cutscene_")
         && this.position().subtract(this.xo, this.yo, this.zo).horizontalDistanceSqr() < 1.0E-4) {
         float delta = Mth.wrapDegrees(this.getYRot() - this.yBodyRot);
         this.yBodyRot = Mth.wrapDegrees(this.yBodyRot + Mth.clamp(delta, -9.0F, 9.0F));
      } else {
         super.tickHeadTurn(yBodyRotTarget);
      }
   }

   public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
      boolean attackedEscort = Combat.claimOf(source.getEntity()).escortId().filter(this.getUUID()::equals).isPresent();
      return this.fighter == null && !attackedEscort && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(level, source);
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
      return !Combat.storyAllows(source.getEntity(), this)
         ? false
         : !this.isInvulnerableTo(level, source) && (this.fighter == null || this.fighter.onHurt(source, damage)) && super.hurtServer(level, source, damage);
   }

   public boolean isPushable() {
      return this.fighter != null && super.isPushable();
   }

   protected void doPush(Entity entity) {
      if (this.fighter != null && this.sharesSpace(entity)) {
         super.doPush(entity);
      }
   }

   public void push(Entity other) {
      if (this.sharesSpace(other)) {
         super.push(other);
      }
   }

   public void push(double x, double y, double z) {
      if (this.fighter != null) {
         super.push(x, y, z);
      }
   }

   public void wanderNear(BlockPos home, int radius) {
      this.setHomeTo(home, radius);
   }

   public boolean transientSpawn() {
      return this.transientSpawn;
   }

   public void setTransientSpawn(boolean transientSpawn) {
      this.transientSpawn = transientSpawn;
   }

   public boolean shouldBeSaved() {
      return !this.transientSpawn && super.shouldBeSaved();
   }

   protected void addAdditionalSaveData(ValueOutput output) {
      super.addAdditionalSaveData(output);
      output.putString("npc", this.npcId());
      output.putString("look", this.look());
   }

   protected void readAdditionalSaveData(ValueInput input) {
      super.readAdditionalSaveData(input);
      this.entityData.set(NPC, input.getStringOr("npc", ""));
      this.setLook(input.getStringOr("look", "commoner"));
   }

   public boolean removeWhenFarAway(double distanceSquared) {
      return false;
   }

   public boolean canBeLeashed() {
      return false;
   }

   protected boolean shouldDropLoot(ServerLevel level) {
      return false;
   }

   public boolean shouldDropExperience() {
      return false;
   }

   protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean playerKilled) {
   }

   public boolean shouldShowName() {
      return false;
   }
}
