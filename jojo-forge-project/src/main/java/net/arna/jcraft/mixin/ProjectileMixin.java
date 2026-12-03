package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Set;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.moves.hamon.ImproviserMove;
import net.arna.jcraft.common.attack.moves.ranger.RangerFocusMove;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Projectile.class})
public abstract class ProjectileMixin {
   @Shadow
   private boolean hasBeenShot;
   @Unique
   private HamonSpec jcraft$hamon;
   @Unique
   private boolean jcraft$focusYawUpdated;

   @Inject(
      method = {"setOwner(Lnet/minecraft/world/entity/Entity;)V"},
      at = {@At("HEAD")}
   )
   protected void jcraft$hamonize(Entity owner, CallbackInfo ci) {
      Projectile projectile = (Projectile)(Object)this;
      if (projectile.tickCount == 0
         && owner instanceof LivingEntity living
         && JUtils.getSpec(living) instanceof HamonSpec hamon
         && hamon.getCurrentMove() instanceof ImproviserMove
         && hamon.getCharge() >= 10.0F) {
         hamon.drainCharge(10.0F);
         this.jcraft$hamon = hamon;
      }
   }

   @Inject(
      method = {"tick()V"},
      at = {@At("TAIL")}
   )
   protected void jcraft$applyFocusAim(CallbackInfo ci) {
      Projectile projectile = (Projectile)(Object)this;
      if (!projectile.level().isClientSide() && projectile.getOwner() instanceof LivingEntity owner) {
         if (JUtils.getSpec(owner) instanceof RangerSpec && JComponentPlatformUtils.getGunslinger(owner).isFocusActive()) {
            this.jcraft$focusYawUpdated = this.jcraft$focusYawUpdated | RangerFocusMove.steerProjectile(projectile, owner, this.jcraft$focusYawUpdated);
         }
      }
   }

   @Unique
   protected boolean jcraft$shouldDisplayHamonParticles() {
      return this.hasBeenShot && !((Projectile)(Object)this).onGround();
   }

   @WrapMethod(
      method = {"tick()V"}
   )
   protected void jcraft$hamonTrail(Operation<Void> original) {
      if (this.jcraft$hamon == null) {
         original.call(new Object[0]);
      } else {
         Projectile projectile = (Projectile)(Object)this;
         if (!this.hasBeenShot) {
            projectile.playSound((SoundEvent)JSoundRegistry.HAMON_RING.get());
         }

         original.call(new Object[0]);
         if (!projectile.level().isClientSide()) {
            Vec3 position = projectile.position();
            if (this.jcraft$shouldDisplayHamonParticles()) {
               ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
                  (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(),
                  false,
                  position.x(),
                  position.y(),
                  position.z(),
                  0.1F,
                  0.1F,
                  0.1F,
                  0.2F,
                  1
               );

               for (ServerPlayer tracker : JUtils.tracking(projectile)) {
                  tracker.connection.send(packet);
               }
            }
         }
      }
   }

   @Inject(
      method = {"onHit(Lnet/minecraft/world/phys/HitResult;)V"},
      at = {@At("HEAD")}
   )
   protected void jcraft$hamonHit(HitResult result, CallbackInfo ci) {
      if (this.jcraft$hamon != null && result.getType() != Type.MISS) {
         Projectile projectile = (Projectile)(Object)this;
         Entity owner = projectile.getOwner();
         Level level = projectile.level();
         Vec3 center = result.getLocation();
         double size = 1.0;

         for (LivingEntity living : JUtils.generateHitbox(level, center, 1.0, Set.of())) {
            if (living != owner && JUtils.getUserIfStand(living) != owner) {
               this.jcraft$hamon.processTarget(living);
               Attacks.damageLogic(
                  level,
                  living,
                  new AttackData(
                     Vec3.ZERO,
                     10,
                     StunType.BURSTABLE.ordinal(),
                     false,
                     3.0F,
                     true,
                     3,
                     level.damageSources().indirectMagic(owner, null),
                     owner,
                     CommonHitPropertyComponent.HitAnimation.CRUSH,
                     null,
                     false,
                     false
                  )
               );
            }
         }

         if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(
               (SimpleParticleType)JParticleTypeRegistry.HITSPARK_1.get(), center.x(), center.y(), center.z(), 1, 0.0, 0.0, 0.0, 0.0
            );
         }
      }
   }
}
