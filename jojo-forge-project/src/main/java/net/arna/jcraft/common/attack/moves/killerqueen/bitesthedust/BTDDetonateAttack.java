package net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.attack.moves.killerqueen.KQDetonateAttack;
import net.arna.jcraft.common.entity.stand.AbstractKillerQueenEntity;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class BTDDetonateAttack<A extends AbstractKillerQueenEntity<? extends A, ?>> extends AbstractMove<BTDDetonateAttack<A>, A> {
   private final int reach;

   public BTDDetonateAttack(int cooldown, int windup, int duration, float moveDistance, int reach) {
      super(cooldown, windup, duration, moveDistance);
      if (reach < 0) {
         throw new IllegalArgumentException("BTD teleport reach cannot be negative!");
      } else {
         this.reach = reach;
      }
   }

   @NotNull
   @Override
   public MoveType<BTDDetonateAttack<A>> getMoveType() {
      return BTDDetonateAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      BTDPlantAttack<?> btdPlantAttack = attacker.getMove(BTDPlantAttack.class);
      ServerLevel level = (ServerLevel)attacker.level();
      if (btdPlantAttack != null && btdPlantAttack.getEntityMarker() != null) {
         EntityMarker marker = btdPlantAttack.getEntityMarker();
         if (level.getEntity(marker.id()) instanceof LivingEntity btdEntity) {
            KQDetonateAttack.explode(attacker, user, btdEntity.position(), 20.0F, 4.4);
            Vec3 pos = btdEntity.position();
            JCraft.createParticle(level, pos.x, pos.y + 7.0, pos.z, JParticleType.BITES_THE_DUST);
            Vec3 v1 = pos.add(3.0, 3.0, 3.0);
            Vec3 v2 = pos.add(-3.0, -3.0, -3.0);

            for (LivingEntity l : attacker.level()
               .getEntitiesOfClass(
                  LivingEntity.class, new AABB(v1, v2), EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(e -> e != user.getVehicle() && e != user && e != attacker && e != btdEntity)
               )) {
               double sqrDist = l.distanceToSqr(pos);
               if (sqrDist < 9.0) {
                  Vec3 lPos = l.position();
                  if (sqrDist < 2.25) {
                     KQDetonateAttack.explode(attacker, user, lPos, 5.0F, 3.0);
                  } else {
                     KQDetonateAttack.explode(attacker, user, lPos, 2.0F, 2.0);
                  }

                  JCraft.createParticle(level, lPos.x, lPos.y, lPos.z, JParticleType.BOOM);
               }
            }

            if (btdEntity.isAlive()) {
               if (btdPlantAttack.getEntityMarkerType().shouldLoad(marker, level)
                  && JUtils.nullSafeDistanceSqr(btdEntity, attacker.getUser()) <= (double)(this.reach * this.reach)) {
                  btdPlantAttack.getEntityMarkerType().load(marker, level);
               }

               btdEntity.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
            }

            btdPlantAttack.reset();
            return Set.of();
         } else {
            return Set.of();
         }
      } else {
         return Set.of();
      }
   }

   @NonNull
   protected BTDDetonateAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BTDDetonateAttack<A> copy() {
      return this.copyExtras(new BTDDetonateAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getReach()));
   }

   public int getReach() {
      return this.reach;
   }

   public static class Type extends AbstractMove.Type<BTDDetonateAttack<?>> {
      public static final BTDDetonateAttack.Type INSTANCE = new BTDDetonateAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BTDDetonateAttack<?>>, BTDDetonateAttack<?>> buildCodec(Instance<BTDDetonateAttack<?>> instance) {
         return instance.group(
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("reach").forGetter(BTDDetonateAttack::getReach)
            )
            .apply(instance, BTDDetonateAttack::new);
      }
   }
}
