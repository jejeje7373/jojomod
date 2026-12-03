package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.AbstractMap.SimpleEntry;
import java.util.Map.Entry;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class PredictionMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<PredictionMove<A>, A> {
   private final Map<Entity, Vec3> predictionInfo = new WeakHashMap<>();

   public PredictionMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<PredictionMove<A>> getMoveType() {
      return PredictionMove.Type.INSTANCE.cast();
   }

   public boolean canBeQueued(A attacker) {
      return false;
   }

   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.predictionInfo.clear();
      if (attacker.getUser() instanceof ServerPlayer player) {
         NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_EPITAPH_STATE, new FriendlyByteBuf(Unpooled.buffer().writeBoolean(true)));
      }
   }

   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (moveStun == this.getWindupPoint()) {
         this.beginPrediction(attacker);
      }

      if (attacker.tickCount % 2 == 0) {
         this.tickPredictions(attacker);
         if (attacker.hasUser()) {
            attacker.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 2, true, false));
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return Set.of();
   }

   public boolean onInitMove(A attacker, MoveClass moveClass) {
      if (moveClass == MoveClass.ULTIMATE && attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
         if (cooldowns.getCooldown(CooldownType.STAND_ULTIMATE) <= 0) {
            cooldowns.setCooldown(CooldownType.STAND_ULTIMATE, 20);
            this.finishPrediction(attacker);
         }

         return true;
      } else {
         return false;
      }
   }

   public void beginPrediction(A attacker) {
      if (attacker.getUser() instanceof ServerPlayer player) {
         for (Entity entity : getEntitiesToCatch(attacker.level(), attacker, player)) {
            this.predictionInfo.put(entity, entity.position());
         }

         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeBoolean(true);
         buf.writeVarInt(this.getWindupPoint());
         NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_TIME_ERASE_PREDICTION_STATE, buf);
      }
   }

   public void finishPrediction(A attacker) {
      for (Entry<Entity, Vec3> prediction : this.predictionInfo.entrySet()) {
         Entity entity = prediction.getKey();
         if (entity != null) {
            Vec3 pos = prediction.getValue();
            entity.teleportToWithTicket(pos.x, pos.y, pos.z);
         }
      }

      cancelPrediction(attacker, this.predictionInfo);
      attacker.cancelMove();
   }

   public void cancelPrediction(A attacker) {
      cancelPrediction(attacker, this.predictionInfo);
   }

   public static void cancelPrediction(StandEntity<?, ?> attacker, Map<Entity, Vec3> predictionInfo) {
      if (attacker.getUser() instanceof ServerPlayer player) {
         NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_EPITAPH_STATE, new FriendlyByteBuf(Unpooled.buffer().writeBoolean(false)));
         NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_TIME_ERASE_PREDICTION_STATE, new FriendlyByteBuf(Unpooled.buffer().writeBoolean(false)));
      }

      predictionInfo.clear();
   }

   public void tickPredictions(A attacker) {
      Map<Entity, Vec3> predictions = new HashMap<>(this.predictionInfo);
      updatePredictions(predictions, attacker.getMoveStun());
      this.predictionInfo.clear();
      this.predictionInfo.putAll(predictions);
   }

   public static List<Entity> getEntitiesToCatch(Level world, StandEntity<?, ?> stand, Player player) {
      return world != null && stand != null
         ? world.getEntitiesOfClass(
            Entity.class,
            stand.getBoundingBox().inflate(64.0),
            EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != stand && e != player && !e.getType().is(JTagRegistry.UNAFFECTED_BY_EPITAPH))
         )
         : Collections.emptyList();
   }

   public static void updatePredictions(Map<Entity, Vec3> predictions, int ticksLeft) {
      Set<Entity> updated = new HashSet<>();

      for (Entry<Entity, Vec3> prediction : predictions.entrySet()) {
         updatePrediction(predictions, prediction, updated, ticksLeft);
      }
   }

   private static void updatePrediction(Map<Entity, Vec3> predictions, Entry<Entity, Vec3> prediction, Set<Entity> updated, int ticksLeft) {
      Entity entity = prediction.getKey();
      if (!updated.contains(entity)) {
         updated.add(entity);
         if (entity != null && entity.isAlive()) {
            Level world = entity.level();
            Vec3 currentPos = entity.position().add(0.0, 0.1, 0.0);
            Vec3 futurePos = currentPos;
            boolean changed = false;
            Vec3i gravity = GravityChangerAPI.getGravityDirection(entity).getNormal();
            Vec3 drop = new Vec3((double)gravity.getX(), (double)gravity.getY(), (double)gravity.getZ())
               .scale(0.024525 * (double)ticksLeft * (double)ticksLeft);
            if (!entity.onGround() && !entity.isUnderWater() && !entity.isInLava()) {
               futurePos = currentPos.add(drop);
               changed = true;
            }

            Vec3 velocity = entity.getDeltaMovement();
            if (entity instanceof Player player) {
               velocity = JComponentPlatformUtils.getMiscData(player).getDesiredVelocity();
            }

            if (velocity.lengthSqr() > 1.0E-4) {
               Vec3 velocityComp = new Vec3(
                  velocity.x * (double)ticksLeft, Math.max(0.0, velocity.y * (double)ticksLeft), velocity.z * (double)ticksLeft
               );
               futurePos = futurePos.add(velocityComp);
               changed = true;
            }

            Entity vehicle = entity.getVehicle();
            if (vehicle != null) {
               if (!predictions.containsKey(vehicle)) {
                  return;
               }

               Entry<Entity, Vec3> vehiclePrediction = new SimpleEntry<>(vehicle, predictions.get(vehicle));
               updatePrediction(predictions, vehiclePrediction, updated, ticksLeft);
               futurePos = futurePos.add(vehiclePrediction.getValue().subtract(vehiclePrediction.getKey().position()));
            }

            if (changed) {
               BlockHitResult hitResult = world.clip(new ClipContext(currentPos, futurePos, Block.COLLIDER, Fluid.SOURCE_ONLY, entity));
               prediction.setValue(hitResult.getLocation());
            }
         }
      }
   }

   @NonNull
   protected PredictionMove<A> getThis() {
      return this;
   }

   @NonNull
   public PredictionMove<A> copy() {
      return this.copyExtras(new PredictionMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<PredictionMove<?>> {
      public static final PredictionMove.Type INSTANCE = new PredictionMove.Type();

      @NonNull
      @Override
      protected App<Mu<PredictionMove<?>>, PredictionMove<?>> buildCodec(Instance<PredictionMove<?>> instance) {
         return this.baseDefault(instance, PredictionMove::new);
      }
   }
}
