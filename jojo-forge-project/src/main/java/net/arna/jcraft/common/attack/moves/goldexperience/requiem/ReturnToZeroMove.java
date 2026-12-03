package net.arna.jcraft.common.attack.moves.goldexperience.requiem;

import com.jojo.mod.mob.StandMobSupport;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.marker.EntityMarkerType;
import net.arna.jcraft.common.marker.RewindData;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class ReturnToZeroMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<ReturnToZeroMove<A>, A> {
   private final int radius;
   private final int reach;
   private final EntityMarkerType entityMarkerType;
   private final List<EntityMarker> returnEntityMarkers = new LinkedList<>();
   private final List<RewindData> returnInfo = new ArrayList<>();
   private boolean started;

   public ReturnToZeroMove(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      int radius,
      int reach,
      @NonNull Set<ResourceLocation> rewindIds,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> extractor,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> injector
   ) {
      super(cooldown, windup, duration, moveDistance);
      if (rewindIds == null) {
         throw new NullPointerException("rewindIds is marked non-null but is null");
      } else if (extractor == null) {
         throw new NullPointerException("extractor is marked non-null but is null");
      } else if (injector == null) {
         throw new NullPointerException("injector is marked non-null but is null");
      } else if (radius < 0) {
         throw new IllegalArgumentException("radius cannot be negative!");
      } else {
         this.radius = radius;
         if (reach < 0) {
            throw new IllegalArgumentException("RTZ teleport reach cannot be negative!");
         } else {
            this.reach = reach;
            this.entityMarkerType = EntityMarkerType.defaultType(rewindIds, extractor, injector);
         }
      }
   }

   @NotNull
   @Override
   public MoveType<ReturnToZeroMove<A>> getMoveType() {
      return ReturnToZeroMove.Type.INSTANCE.cast();
   }

   @Override
   public void tick(A attacker) {
      this.tickReturnInfo(attacker);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      List<Entity> toReturn = baseEntity.level()
         .getEntitiesOfClass(Entity.class, baseEntity.getBoundingBox().inflate((double)this.radius), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != baseEntity && e != user));
      this.returnEntityMarkers.clear();
      this.returnInfo.clear();

      for (Entity entity : toReturn) {
         if (this.entityMarkerType.shouldSave(entity.getUUID(), entity)) {
            this.returnEntityMarkers.add(this.entityMarkerType.save(entity.getUUID(), entity));
            this.returnInfo.add(new RewindData(entity.getEyePosition(), entity));
         }
      }

      this.started = true;
      Set var10000 = Set.of();
      StandMobSupport.onReturnToZeroPrepared(attacker);
      return var10000;
   }

   public boolean returnToZero(A attacker) {
      if (!this.started) {
         return false;
      } else {
         ServerLevel level = (ServerLevel)attacker.getEntityWorld();

         for (EntityMarker marker : this.returnEntityMarkers) {
            if (this.entityMarkerType.shouldLoad(marker, level)
               && JUtils.nullSafeDistanceSqr(level.getEntity(marker.id()), attacker.getUser()) <= (double)(this.reach * this.reach)) {
               this.entityMarkerType.load(marker, level);
            }
         }

         this.started = false;
         this.returnEntityMarkers.clear();
         this.returnInfo.clear();
         attacker.getBaseEntity().playSound((SoundEvent)JSoundRegistry.GER_RTZ.get(), 1.0F, 1.0F);
         StandMobSupport.onReturnToZeroActivated(attacker);
         return true;
      }
   }

   public void tickReturnInfo(A attacker) {
      if (attacker.getUser() instanceof ServerPlayer serverPlayer) {
         for (RewindData data : this.returnInfo) {
            Entity entity = data.entity();
            if (entity != null && entity.isAlive()) {
               Vec3 position = data.originalPos();
               FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
               buf.writeShort(7);
               buf.writeInt(entity.getId());
               buf.writeDouble(position.x());
               buf.writeDouble(position.y());
               buf.writeDouble(position.z());
               ServerChannelFeedbackPacket.send(serverPlayer, buf);
            }
         }
      }
   }

   @NonNull
   protected ReturnToZeroMove<A> getThis() {
      return this;
   }

   @NonNull
   public ReturnToZeroMove<A> copy() {
      return this.copyExtras(
         new ReturnToZeroMove<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getRadius(),
            this.getReach(),
            this.entityMarkerType.getIds(),
            this.entityMarkerType.getDataHandler().extractor(),
            this.entityMarkerType.getDataHandler().injector()
         )
      );
   }

   public int getRadius() {
      return this.radius;
   }

   public int getReach() {
      return this.reach;
   }

   public EntityMarkerType getEntityMarkerType() {
      return this.entityMarkerType;
   }

   public List<RewindData> getReturnInfo() {
      return this.returnInfo;
   }

   public static class Type extends AbstractMove.Type<ReturnToZeroMove<?>> {
      public static final ReturnToZeroMove.Type INSTANCE = new ReturnToZeroMove.Type();

      @NotNull
      @Override
      protected App<Mu<ReturnToZeroMove<?>>, ReturnToZeroMove<?>> buildCodec(Instance<ReturnToZeroMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("radius").forGetter(ReturnToZeroMove::getRadius),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("reach").forGetter(ReturnToZeroMove::getReach),
               ResourceLocation.CODEC
                  .listOf()
                  .<java.util.Set<ResourceLocation>>xmap(HashSet::new, ArrayList::new)
                  .fieldOf("rewindIds")
                  .forGetter(move -> move.getEntityMarkerType().getOrderedIds()),
               JRegistries.EXTRACTOR_CODEC.fieldOf("extractor").forGetter(move -> move.getEntityMarkerType().getDataHandler().extractor()),
               JRegistries.INJECTOR_CODEC.fieldOf("injector").forGetter(move -> move.getEntityMarkerType().getDataHandler().injector())
            )
            .apply(instance, this.applyExtras(ReturnToZeroMove::new));
      }
   }
}
