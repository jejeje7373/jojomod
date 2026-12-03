package net.arna.jcraft.common.attack.moves.mandom;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.BlockMarkerMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.marker.BlockMarker;
import net.arna.jcraft.common.marker.BlockMarkerMoves;
import net.arna.jcraft.common.marker.BlockMarkerType;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.marker.EntityMarkerType;
import net.arna.jcraft.common.marker.Identifiers;
import net.arna.jcraft.common.marker.RewindData;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.TriConsumer;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public final class CountdownMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<CountdownMove<A>, A> implements BlockMarkerMove {
   private static final int COUNTDOWN_COOLDOWN_TICKS = 120;
   public static final Set<ResourceLocation> ENTITY_STUFF_TO_SAVE = Set.of(
      Identifiers.POSITION,
      Identifiers.YAW,
      Identifiers.YAW_HEAD,
      Identifiers.PITCH,
      Identifiers.VELOCITY,
      Identifiers.FALL_DISTANCE,
      Identifiers.FOOD_DATA,
      Identifiers.BLOOD_GAUGE,
      Identifiers.HAMON_CHARGE,
      Identifiers.HEALTH,
      Identifiers.AIR,
      Identifiers.ACTIVE_EFFECTS,
      Identifiers.VEHICLE
   );
   static final BlockMarkerType BLOCK_MARKER_TYPE = new BlockMarkerType((pos, state) -> JServerConfig.MANDOM_AFFECTS_BLOCKS.getValue(), (marker, level) -> true);
   private final int radius;
   private final int maxCountdownTicks;
   private final List<EntityMarker> timeEntityMarkers = new LinkedList<>();
   private final List<BlockMarker> timeBlockMarkers = new ArrayList<>();
   private boolean resolving;
   private final EntityMarkerType entityMarkerType;
   private final List<RewindData> rewindInfo = new ArrayList<>();
   private boolean countdownActive = false;
   private int countdownTicks;
   private BlockPos attackerBlockPos;
   private final UUID uuid = UUID.randomUUID();
   private final List<Boolean> iteration = new LinkedList<>();
   private Level lastLevel = null;

   public CountdownMove(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      int radius,
      int maxCountdownTicks,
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
         if (maxCountdownTicks < 0) {
            throw new IllegalArgumentException("maxCountdownTicks cannot be negative!");
         } else {
            this.maxCountdownTicks = maxCountdownTicks;
            this.entityMarkerType = EntityMarkerType.defaultType(rewindIds, extractor, injector);
         }
      }
   }

   @NotNull
   @Override
   public MoveType<CountdownMove<A>> getMoveType() {
      return CountdownMove.Type.INSTANCE.cast();
   }

   public void tick(A attacker) {
      super.tick(attacker);
      if (++this.countdownTicks > this.maxCountdownTicks) {
         this.countdownActive = false;
      }

      if (!this.countdownActive) {
         this.countdownTicks = 0;
      } else {
         this.tickCountdownInfo(attacker);
      }
   }

   @Override
   public boolean addBlock(@NonNull BlockPos pos, @NonNull BlockState state, @NonNull Level level) {
      if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (!this.countdownActive) {
         return false;
      } else if (!this.isInRange(pos, level)) {
         return false;
      } else if (!this.resolving && BLOCK_MARKER_TYPE.shouldSave(pos, state)) {
         for (BlockMarker timeBlockMarker : this.timeBlockMarkers) {
            if (timeBlockMarker.pos().equals(pos)) {
               return false;
            }
         }

         this.timeBlockMarkers.add(BLOCK_MARKER_TYPE.save(pos, state));
         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean removeBlock(@NonNull BlockPos pos, @NonNull Level level) {
      if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (this.countdownActive && this.isInRange(pos, level) && !this.resolving) {
         BlockMarker match = null;

         for (BlockMarker timeBlockMarker : this.timeBlockMarkers) {
            if (timeBlockMarker.pos().equals(pos)) {
               match = timeBlockMarker;
               break;
            }
         }

         if (match != null) {
            this.timeBlockMarkers.remove(match);
         }

         return match != null;
      } else {
         return false;
      }
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      this.lastLevel = attacker.level();
      if (this.isRecording()) {
         this.getIteration().add(false);
      }

      BlockMarkerMoves.add(attacker, this);
      List<Entity> toCapture = attacker.level()
         .getEntitiesOfClass(Entity.class, attacker.getBoundingBox().inflate((double)this.radius), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != attacker));
      if (!(user instanceof Player player) || !player.isCreative() && !player.isSpectator()) {
         toCapture.add(user);
      }

      this.timeEntityMarkers.clear();
      this.timeBlockMarkers.clear();
      this.rewindInfo.clear();
      this.attackerBlockPos = attacker.blockPosition();

      for (Entity entity : toCapture) {
         if (this.entityMarkerType.shouldSave(entity.getUUID(), entity)) {
            this.timeEntityMarkers.add(this.entityMarkerType.save(entity.getUUID(), entity));
            this.rewindInfo.add(new RewindData(entity.getEyePosition(), entity));
         }
      }

      this.countdownActive = true;
      this.countdownTicks = 0;
      this.resolving = false;
      CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
      cooldowns.setCooldown(CooldownType.UTILITY, 120);
      cooldowns.setCooldown(CooldownType.STAND_ULTIMATE, 120);
      return Set.of();
   }

   public void tickCountdownInfo(A attacker) {
      if (attacker.getUser() instanceof ServerPlayer serverPlayer) {
         if (!this.rewindInfo.isEmpty()) {
            for (RewindData data : this.rewindInfo) {
               Entity entity = data.entity();
               if (entity != null && entity.isAlive()) {
                  Vec3 position = data.originalPos();
                  FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                  buf.writeInt(entity.getId());
                  buf.writeDouble(position.x());
                  buf.writeDouble(position.y());
                  buf.writeDouble(position.z());
                  Vector3f color = attacker.getAuraColor();
                  buf.writeFloat(color.x());
                  buf.writeFloat(color.y());
                  buf.writeFloat(color.z());
                  NetworkManager.sendToPlayer(serverPlayer, JPacketRegistry.S2C_MANDOM_DATA, buf);
               }
            }
         }
      }
   }

   @Override
   public boolean isInRange(@NonNull BlockPos pos, @NonNull Level level) {
      if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         return level == this.lastLevel && pos.distSqr(this.attackerBlockPos) <= (double)(this.radius * this.radius);
      }
   }

   @Override
   public boolean isRecording() {
      return this.countdownActive;
   }

   @NonNull
   protected CountdownMove<A> getThis() {
      return this;
   }

   @NonNull
   public CountdownMove<A> copy() {
      return this.copyExtras(
         new CountdownMove<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getRadius(),
            this.getMaxCountdownTicks(),
            this.entityMarkerType.getIds(),
            this.entityMarkerType.getDataHandler().extractor(),
            this.entityMarkerType.getDataHandler().injector()
         )
      );
   }

   public int getRadius() {
      return this.radius;
   }

   public int getMaxCountdownTicks() {
      return this.maxCountdownTicks;
   }

   public List<EntityMarker> getTimeEntityMarkers() {
      return this.timeEntityMarkers;
   }

   public List<BlockMarker> getTimeBlockMarkers() {
      return this.timeBlockMarkers;
   }

   @Override
   public boolean isResolving() {
      return this.resolving;
   }

   @Override
   public void setResolving(boolean resolving) {
      this.resolving = resolving;
   }

   public EntityMarkerType getEntityMarkerType() {
      return this.entityMarkerType;
   }

   public List<RewindData> getRewindInfo() {
      return this.rewindInfo;
   }

   public boolean isCountdownActive() {
      return this.countdownActive;
   }

   public void setCountdownActive(boolean countdownActive) {
      this.countdownActive = countdownActive;
   }

   public int getCountdownTicks() {
      return this.countdownTicks;
   }

   @Override
   public UUID getUuid() {
      return this.uuid;
   }

   @Override
   public List<Boolean> getIteration() {
      return this.iteration;
   }

   public static class Type extends AbstractMove.Type<CountdownMove<?>> {
      public static final CountdownMove.Type INSTANCE = new CountdownMove.Type();

      @NotNull
      @Override
      protected App<Mu<CountdownMove<?>>, CountdownMove<?>> buildCodec(Instance<CountdownMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("radius").forGetter(CountdownMove::getRadius),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("maxCountdownTicks").forGetter(CountdownMove::getMaxCountdownTicks),
               ResourceLocation.CODEC
                  .listOf()
                  .<java.util.Set<ResourceLocation>>xmap(HashSet::new, ArrayList::new)
                  .fieldOf("rewindIds")
                  .forGetter(move -> move.getEntityMarkerType().getOrderedIds()),
               JRegistries.EXTRACTOR_CODEC.fieldOf("extractor").forGetter(move -> move.getEntityMarkerType().getDataHandler().extractor()),
               JRegistries.INJECTOR_CODEC.fieldOf("injector").forGetter(move -> move.getEntityMarkerType().getDataHandler().injector())
            )
            .apply(instance, this.applyExtras(CountdownMove::new));
      }
   }
}
