package net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import io.netty.buffer.Unpooled;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.NonNull;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.marker.EntityMarkerType;
import net.arna.jcraft.common.marker.Identifiers;
import net.arna.jcraft.common.marker.RewindData;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class BTDPlantAttack<A extends StandEntity<? extends A, ?>> extends AbstractSimpleAttack<BTDPlantAttack<A>, A> {
   public static final Set<ResourceLocation> ENTITY_STUFF_TO_SAVE = Set.of(
      Identifiers.POSITION, Identifiers.YAW, Identifiers.YAW_HEAD, Identifiers.PITCH, Identifiers.VELOCITY
   );
   private EntityMarker entityMarker;
   private final EntityMarkerType entityMarkerType;
   private RewindData rewindInfo;

   public BTDPlantAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      int stun,
      float hitboxSize,
      float offset,
      @NonNull Set<ResourceLocation> rewindIds,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> extractor,
      @NonNull TriConsumer<ResourceLocation, Entity, CompoundTag> injector
   ) {
      super(cooldown, windup, duration, moveDistance, 0.0F, stun, hitboxSize, 0.0F, offset);
      if (rewindIds == null) {
         throw new NullPointerException("rewindIds is marked non-null but is null");
      } else if (extractor == null) {
         throw new NullPointerException("extractor is marked non-null but is null");
      } else if (injector == null) {
         throw new NullPointerException("injector is marked non-null but is null");
      } else {
         this.entityMarkerType = EntityMarkerType.defaultType(rewindIds, extractor, injector);
      }
   }

   public void reset() {
      this.entityMarker = null;
      this.rewindInfo = null;
   }

   @NotNull
   @Override
   public MoveType<BTDPlantAttack<A>> getMoveType() {
      return BTDPlantAttack.Type.INSTANCE.cast();
   }

   public void tick(A attacker) {
      if (attacker.hasUser()) {
         this.tickBomb(attacker);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (targets.isEmpty()) {
         return Set.of();
      } else {
         Entity btdEntity = JUtils.getUserIfStand(targets.stream().findFirst().orElseThrow());
         if (this.entityMarkerType.shouldSave(btdEntity.getUUID(), btdEntity)) {
            this.entityMarker = this.entityMarkerType.save(btdEntity.getUUID(), btdEntity);
            this.rewindInfo = new RewindData(btdEntity.position(), btdEntity);
         }

         return targets;
      }
   }

   public void tickBomb(A stand) {
      if (stand.getUser() instanceof ServerPlayer player) {
         this.displayBTDParticles(stand, player);
      }
   }

   private void displayBTDParticles(A stand, @NonNull ServerPlayer playerEntity) {
      if (playerEntity == null) {
         throw new NullPointerException("playerEntity is marked non-null but is null");
      } else if (this.rewindInfo != null) {
         Entity bombEntity = this.rewindInfo.entity();
         Vec3 bombPos = this.rewindInfo.originalPos();
         boolean bombExists = bombEntity != null;
         double dX1 = 0.0;
         double dY1 = 0.0;
         double dZ1 = 0.0;
         double dX2 = 0.0;
         double dY2 = 0.0;
         double dZ2 = 0.0;
         AABB bBox = null;
         if (bombEntity != null) {
            dX1 = bombEntity.getX();
            dY1 = bombEntity.getY();
            dZ1 = bombEntity.getZ();
            bBox = bombEntity.getBoundingBox();
            dX2 = bBox.getXsize();
            dY2 = bBox.getYsize();
            dZ2 = bBox.getZsize();
         }

         if (bombExists) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeShort(9);
            buf.writeDouble(dX1);
            buf.writeDouble(dY1);
            buf.writeDouble(dZ1);
            buf.writeDouble(dX2);
            buf.writeDouble(dY2);
            buf.writeDouble(dZ2);
            buf.writeDouble(bombPos.x);
            buf.writeDouble(bombPos.y);
            buf.writeDouble(bombPos.z);
            boolean anyInRange = false;
            Vec3 pos = bombEntity.position();
            Vec3 v1 = pos.add(3.0, 3.0, 3.0);
            Vec3 v2 = pos.add(-3.0, -3.0, -3.0);

            for (LivingEntity l : stand.level().getEntitiesOfClass(LivingEntity.class, new AABB(v1, v2), EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(e -> e != bombEntity))) {
               if (l.distanceToSqr(pos) < 9.0) {
                  anyInRange = true;
                  break;
               }
            }

            buf.writeBoolean(anyInRange);
            if (bBox.getSize() > 0.0) {
               ServerChannelFeedbackPacket.send(playerEntity, buf);
            }
         }
      }
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      A attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      BTDPlantAttack btdPlantAttack = attacker.getMove(BTDPlantAttack.class);
      return btdPlantAttack != null && btdPlantAttack.getEntityMarker() != null ? MoveSelectionResult.USE : MoveSelectionResult.PASS;
   }

   @NonNull
   protected BTDPlantAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BTDPlantAttack<A> copy() {
      return this.copyExtras(
         new BTDPlantAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getStun(),
            this.getHitboxSize(),
            this.getOffset(),
            this.entityMarkerType.getIds(),
            this.entityMarkerType.getDataHandler().extractor(),
            this.entityMarkerType.getDataHandler().injector()
         )
      );
   }

   public EntityMarker getEntityMarker() {
      return this.entityMarker;
   }

   public EntityMarkerType getEntityMarkerType() {
      return this.entityMarkerType;
   }

   public RewindData getRewindInfo() {
      return this.rewindInfo;
   }

   public static class Type extends AbstractSimpleAttack.Type<BTDPlantAttack<?>> {
      public static final BTDPlantAttack.Type INSTANCE = new BTDPlantAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BTDPlantAttack<?>>, BTDPlantAttack<?>> buildCodec(Instance<BTDPlantAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.stun(),
               this.hitboxSize(),
               this.offset(),
               ResourceLocation.CODEC
                  .listOf()
                  .xmap(list -> list.stream().collect(Collectors.toSet()), set -> set.stream().toList())
                  .fieldOf("rewindIds")
                  .forGetter(move -> move.getEntityMarkerType().getIds()),
               JRegistries.EXTRACTOR_CODEC.fieldOf("extractor").forGetter(move -> move.getEntityMarkerType().getDataHandler().extractor()),
               JRegistries.INJECTOR_CODEC.fieldOf("injector").forGetter(move -> move.getEntityMarkerType().getDataHandler().injector())
            )
            .apply(instance, this.applyAttackExtras(BTDPlantAttack::new));
      }
   }
}
