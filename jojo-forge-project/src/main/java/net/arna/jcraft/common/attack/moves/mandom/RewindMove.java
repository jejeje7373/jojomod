package net.arna.jcraft.common.attack.moves.mandom;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.marker.BlockMarker;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class RewindMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<RewindMove<A>, A> {
   private final int reach;

   public RewindMove(int cooldown, int windup, int duration, float moveDistance, int reach) {
      super(cooldown, windup, duration, moveDistance);
      if (reach < 0) {
         throw new IllegalArgumentException("Rewind teleport reach cannot be negative!");
      } else {
         this.reach = reach;
      }
   }

   @NotNull
   @Override
   public MoveType<RewindMove<A>> getMoveType() {
      return RewindMove.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      CountdownMove countdownMove = attacker.getMove(CountdownMove.class);
      if (countdownMove != null && countdownMove.isCountdownActive()) {
         ServerLevel level = (ServerLevel)attacker.level();
         if (user instanceof ServerPlayer serverPlayer) {
            ShaderActivationPacket.sendMandomRewind(serverPlayer, 23, attacker.getAuraColor());
         }

         List<BlockMarker> blockMarkers = countdownMove.getTimeBlockMarkers();
         countdownMove.setResolving(true);

         for (BlockMarker marker : blockMarkers) {
            if (CountdownMove.BLOCK_MARKER_TYPE.shouldLoad(marker, level)) {
               CountdownMove.BLOCK_MARKER_TYPE.load(marker, level);
            }
         }

         List<EntityMarker> entityMarkers = countdownMove.getTimeEntityMarkers();

         for (EntityMarker markerx : entityMarkers) {
            if (countdownMove.getEntityMarkerType().shouldLoad(markerx, level)
               && JUtils.nullSafeDistanceSqr(level.getEntity(markerx.id()), attacker.getUser()) <= (double)(this.reach * this.reach)) {
               countdownMove.getEntityMarkerType().load(markerx, level);
            }
         }

         countdownMove.getIteration().add(true);
         entityMarkers.clear();
         blockMarkers.clear();
         countdownMove.getRewindInfo().clear();
         countdownMove.setCountdownActive(false);
         return Set.of();
      } else {
         return Set.of();
      }
   }

   @NonNull
   protected RewindMove<A> getThis() {
      return this;
   }

   @NonNull
   public RewindMove<A> copy() {
      return this.copyExtras(new RewindMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), 200));
   }

   public int getReach() {
      return this.reach;
   }

   public static final class Type extends AbstractMove.Type<RewindMove<?>> {
      public static final RewindMove.Type INSTANCE = new RewindMove.Type();

      @NotNull
      @Override
      protected App<Mu<RewindMove<?>>, RewindMove<?>> buildCodec(Instance<RewindMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("reach").forGetter(RewindMove::getReach)
            )
            .apply(instance, this.applyExtras(RewindMove::new));
      }
   }
}
