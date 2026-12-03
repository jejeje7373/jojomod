package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class RemoteScalpelMove extends AbstractMove<RemoteScalpelMove, MetallicaEntity> {
   public RemoteScalpelMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<RemoteScalpelMove> getMoveType() {
      return RemoteScalpelMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      Vec3 eyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
      Vec3 rotVec = user.getLookAngle();
      HitResult hitResult = JUtils.raycastAll(user, eyePos, eyePos.add(rotVec.scale(12.0)), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE);
      if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
         return Set.of();
      } else {
         Vec3 hitPos = hitResult.getLocation();
         Vec3 upVec = GravityChangerAPI.getEyeOffset(user);
         attacker.level()
            .playSound(
               null,
               hitPos.x,
               hitPos.y,
               hitPos.z,
               (SoundEvent)JSoundRegistry.METALLICA_SCALPEL_SUMMON.get(),
               SoundSource.PLAYERS,
               1.0F,
               1.0F
            );

         for (int i = 1; i < 4; i++) {
            ScalpelProjectile scalpel = ScalpelProjectile.fromMetallica(attacker);
            if (scalpel != null) {
               scalpel.setTempNoGrav();
               scalpel.setPos(hitPos.add(upVec.scale(0.25 * (double)i)));
               scalpel.setDeltaMovement(upVec.scale(0.25));
               attacker.level().addFreshEntity(scalpel);
            }
         }

         return Set.of();
      }
   }

   @NonNull
   protected RemoteScalpelMove getThis() {
      return this;
   }

   @NonNull
   public RemoteScalpelMove copy() {
      return this.copyExtras(new RemoteScalpelMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<RemoteScalpelMove> {
      public static final RemoteScalpelMove.Type INSTANCE = new RemoteScalpelMove.Type();

      @NonNull
      @Override
      protected App<Mu<RemoteScalpelMove>, RemoteScalpelMove> buildCodec(Instance<RemoteScalpelMove> instance) {
         return this.baseDefault(instance, RemoteScalpelMove::new);
      }
   }
}
