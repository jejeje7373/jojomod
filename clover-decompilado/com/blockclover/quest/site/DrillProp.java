package com.blockclover.quest.site;

import com.blockclover.aim.SpellClip;
import com.blockclover.encounter.FightGroups;
import com.blockclover.worldevent.EventPropMark;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public class DrillProp extends Entity implements GeoEntity {
   public static final double SWING_LENGTH = 1.125;
   private static final double SWING_HALF_DEPTH = 0.075;
   private static final int HIT_TICKS = 12;
   public static final int FLY_TICKS = 40;
   private static final int BURST_TICKS = 8;
   private static final EntityDataAccessor<Integer> SPOT = SynchedEntityData.defineId(DrillProp.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> CARRIER = SynchedEntityData.defineId(DrillProp.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Long> HIT = SynchedEntityData.defineId(DrillProp.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Byte> EVENT_MARK = SynchedEntityData.defineId(DrillProp.class, EntityDataSerializers.BYTE);
   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
   private final DrillProp.Kind kind;
   @Nullable
   private UUID owner;
   private long shownHit = -1L;

   public DrillProp(EntityType<? extends DrillProp> type, Level level) {
      super(type, level);
      this.kind = kind(type);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   private static DrillProp.Kind kind(EntityType<?> type) {
      String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();

      for (DrillProp.Kind k : DrillProp.Kind.values()) {
         if (k.id.equals(id)) {
            return k;
         }
      }

      throw new IllegalStateException("No prop " + id);
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(SPOT, 0);
      builder.define(CARRIER, 0);
      builder.define(HIT, -1L);
      builder.define(EVENT_MARK, (byte)0);
   }

   public EventPropMark eventMark() {
      return EventPropMark.decode((Byte)this.entityData.get(EVENT_MARK));
   }

   public void setEventMark(EventPropMark mark) {
      this.entityData.set(EVENT_MARK, (byte)mark.ordinal());
   }

   public DrillProp.Kind kind() {
      return this.kind;
   }

   public Vec3 hittableFace(double gameTime) {
      return switch (this.kind) {
         case DUMMY -> this.position().add(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(0.26875)).add(0.0, 1.21875, 0.0);
         case TARGET -> this.position().add(-0.1, 0.5, 0.0);
         case SWING -> {
            double angle = DrillRules.swing(gameTime, this.spot());
            yield swingCenter(this.position(), Math.cos(angle), Math.sin(angle)).add(-0.075, 0.0, 0.0);
         }
         default -> this.getBoundingBox().getCenter();
      };
   }

   private static Vec3 swingCenter(Vec3 pivot, double cos, double sin) {
      return pivot.add(0.0, -1.125 * cos, -1.125 * sin);
   }

   public boolean visibleFrom(Entity observer) {
      return this.visibleFrom(observer, observer.getEyePosition());
   }

   public boolean visibleFrom(Entity observer, Vec3 origin) {
      AABB box = this.getBoundingBox().inflate(0.1);
      BlockHitResult hit = SpellClip.clip(this.level(), origin, box.getCenter(), observer);
      if (hit.getType() != Type.MISS && !box.contains(hit.getLocation())) {
         if (this.kind == DrillProp.Kind.TARGET && !(origin.x > this.getX())) {
            Vec3 paint = this.hittableFace(this.level().getGameTime());
            return SpellClip.clip(this.level(), origin, paint, observer).getType() == Type.MISS;
         } else {
            return false;
         }
      } else {
         return true;
      }
   }

   public int spot() {
      return (Integer)this.entityData.get(SPOT);
   }

   void setSpot(int spot) {
      this.entityData.set(SPOT, spot);
   }

   @Nullable
   UUID owner() {
      return this.owner;
   }

   void setOwner(@Nullable UUID owner) {
      this.owner = owner;
   }

   @Nullable
   public Entity carrier() {
      int id = (Integer)this.entityData.get(CARRIER);
      return id == 0 ? null : this.level().getEntity(id);
   }

   void setCarrier(Entity carrier) {
      this.entityData.set(CARRIER, carrier.getId());
   }

   public long sinceHit() {
      long at = (Long)this.entityData.get(HIT);
      return at < 0L ? -1L : Math.max(0L, this.level().getGameTime() - at);
   }

   void showHit() {
      this.entityData.set(HIT, this.level().getGameTime());
   }

   boolean spent() {
      return (this.kind == DrillProp.Kind.CROW || this.kind == DrillProp.Kind.MOTE) && this.sinceHit() >= 0L;
   }

   public boolean broadcastToPlayer(ServerPlayer player) {
      return this.owner == null || this.owner.equals(player.getUUID()) || !FightGroups.isPublic(this) && FightGroups.canInteract(this, player);
   }

   public void tick() {
      super.tick();
      if (this.kind == DrillProp.Kind.SWING) {
         this.setBoundingBox(this.makeBoundingBox());
      }

      if (!this.level().isClientSide()) {
         boolean left = this.owner != null
            && this.tickCount % 20 == 0
            && this.level().getPlayerByUUID(this.owner) == null
            && (FightGroups.isPublic(this) || FightGroups.participants(this).isEmpty());
         boolean gone = this.spent() && this.sinceHit() >= (this.kind == DrillProp.Kind.CROW ? 40 : 8);
         if (left || gone) {
            this.discard();
         }
      }
   }

   protected AABB makeBoundingBox(Vec3 at) {
      if (this.kind == DrillProp.Kind.TARGET) {
         return new AABB(at.x - 0.1, at.y, at.z - 0.5, at.x + 1.0, at.y + 1.0, at.z + 0.5);
      } else {
         return this.kind != DrillProp.Kind.SWING ? super.makeBoundingBox(at) : this.swingBox(at, this.level().getGameTime());
      }
   }

   private AABB swingBox(Vec3 at, double gameTime) {
      double angle = DrillRules.swing(gameTime, this.spot());
      double cos = Math.cos(angle);
      double sin = Math.sin(angle);
      Vec3 middle = swingCenter(at, cos, sin);
      double zRadius = DrillRules.swingHalfSpan(cos, Math.abs(sin));
      double yRadius = DrillRules.swingHalfSpan(Math.abs(sin), cos);
      return AABB.ofSize(middle, 0.15, yRadius * 2.0, zRadius * 2.0);
   }

   public AABB boxAt(double gameTime) {
      return this.kind == DrillProp.Kind.SWING ? this.swingBox(this.position(), gameTime) : this.getBoundingBox();
   }

   public Vec3 markAnchor(double gameTime) {
      AABB box = this.boxAt(gameTime);
      double x = this.kind == DrillProp.Kind.TARGET ? box.minX : (box.minX + box.maxX) / 2.0;
      return new Vec3(x, box.maxY + 0.3, (box.minZ + box.maxZ) / 2.0);
   }

   public boolean isPickable() {
      return this.kind != DrillProp.Kind.MURAL && this.kind != DrillProp.Kind.GILDING && (Integer)this.entityData.get(CARRIER) == 0 && !this.spent();
   }

   public boolean skipAttackInteraction(Entity source) {
      if (source instanceof ServerPlayer player) {
         Drills.struck(player, this, Drills.Contact.HAND);
      }

      return true;
   }

   public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
      if (this.kind == DrillProp.Kind.POUCH && hand == InteractionHand.MAIN_HAND) {
         if (player instanceof ServerPlayer owner && !HageFieldEncounters.useProp(owner, this) && !PreludePickups.useProp(owner, this)) {
            HolloPouch.pickUp(owner, this);
         }

         return InteractionResult.SUCCESS;
      } else if (hand != InteractionHand.MAIN_HAND
         || this.kind != DrillProp.Kind.WHEEL && this.kind != DrillProp.Kind.GOODS && this.kind != DrillProp.Kind.MEAT && this.kind != DrillProp.Kind.ORE) {
         if (this.kind != DrillProp.Kind.LOG || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
         } else if (player instanceof ServerPlayer carrier) {
            return (InteractionResult)(Drills.struck(carrier, this, Drills.Contact.HAND) ? InteractionResult.SUCCESS : InteractionResult.PASS);
         } else {
            return InteractionResult.CONSUME;
         }
      } else {
         if (player instanceof ServerPlayer owner && !HageFieldEncounters.useProp(owner, this)) {
            RoadFieldwork.use(owner, this);
         }

         return InteractionResult.SUCCESS;
      }
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
      if (source.getEntity() instanceof ServerPlayer player) {
         Drills.struck(player, this, Drills.Contact.SPELL);
      }

      return false;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isIgnoringBlockTriggers() {
      return true;
   }

   public PushReaction getPistonPushReaction() {
      return PushReaction.IGNORE;
   }

   public boolean canBeHitByProjectile() {
      return false;
   }

   public boolean shouldBeSaved() {
      return false;
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController("body", 2, test -> {
         long since = this.sinceHit();
         boolean flying = this.kind == DrillProp.Kind.CROW && since >= 0L;
         if (since >= 0L && (since <= 12L || flying) && this.kind != DrillProp.Kind.LOG) {
            long hit = (Long)this.entityData.get(HIT);
            if (hit != this.shownHit) {
               this.shownHit = hit;
               test.controller().reset();
            }

            return test.setAndContinue(flying ? RawAnimation.begin().thenLoop("hit") : RawAnimation.begin().thenPlayAndHold("hit"));
         } else {
            return test.setAndContinue(RawAnimation.begin().thenLoop("idle"));
         }
      }));
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   public static enum Kind {
      DUMMY("training_dummy", 0.9F, 2.4F),
      TARGET("cast_target", 1.0F, 1.0F),
      SWING("swing_target", 1.0F, 1.0F),
      LOG("training_log", 1.2F, 0.5F),
      CROW("field_crow", 0.6F, 0.7F),
      MOTE("storm_mote", 1.0F, 1.0F),
      WHEEL("road_cart_wheel", 1.0F, 1.0F),
      GOODS("road_goods_bundle", 0.7F, 0.5F),
      POUCH("hollo_pouch", 0.56F, 0.44F),
      MEAT("road_venison", 0.5F, 0.26F),
      ORE("road_iron_deposit", 1.2F, 0.7F),
      MURAL("road_temple_mural", 10.7F, 10.7F),
      GILDING("road_temple_mural_glow", 10.7F, 10.7F),
      BROKEN_CART("encounter_broken_cart", 1.9F, 1.25F),
      GRAIN_SACK("encounter_grain_sacks", 0.9F, 0.72F),
      WRAPPED_PARCEL("encounter_wrapped_parcel", 0.72F, 0.56F),
      WHEEL_PIN("encounter_cart_pin", 0.55F, 0.35F),
      SCOUT_MAP("encounter_map_scroll", 0.65F, 0.35F),
      TORN_HEDGE("encounter_bramble_hedge", 1.65F, 1.15F);

      public final String id;
      public final float width;
      public final float height;

      private Kind(String id, float width, float height) {
         this.id = id;
         this.width = width;
         this.height = height;
      }
   }
}
