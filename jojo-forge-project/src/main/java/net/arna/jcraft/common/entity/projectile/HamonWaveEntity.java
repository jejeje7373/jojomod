package net.arna.jcraft.common.entity.projectile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.client.renderer.features.HamonParticlesFeatureRenderer;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class HamonWaveEntity extends JAttackEntity {
   public final int LIFETIME = 30;
   public final float MAX_SIZE = 10.0F;
   private DamageSource damageSource = null;
   private final Set<UUID> hitEnemies = new HashSet<>();

   public HamonWaveEntity(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.HAMON_WAVE.get(), world);
   }

   @Override
   public void setMaster(LivingEntity m) {
      super.setMaster(m);
      this.damageSource = this.level().damageSources().indirectMagic(m, this);
   }

   public void tick() {
      super.tick();
      if (this.tickCount > 30) {
         this.discard();
      } else {
         if (this.tickCount == 1) {
            this.playSound((SoundEvent)JSoundRegistry.HAMON_RING.get(), 0.8F, 0.3F);
         }

         float size = Mth.lerp((float)this.tickCount / 30.0F, 0.0F, 10.0F);
         Vec3 position = this.position();
         Direction gravity = GravityChangerAPI.getGravityDirection(this);
         if (this.level() instanceof ServerLevel serverLevel) {
            HamonSpec hamonSpec = null;
            if (this.master == null) {
               this.discard();
               return;
            }

            if (JUtils.getSpec(this.master) instanceof HamonSpec typecheck) {
               hamonSpec = typecheck;
            } else {
               JCraft.LOGGER.warn("HamonWaveEntity exists for owner without Hamon!");
            }

            if (this.tickCount % 2 == 0) {
               this.tryHit(size, position, gravity, serverLevel, hamonSpec);
            }
         } else if (this.level() instanceof ClientLevel clientLevel) {
            float numParticles = size * 10.0F;
            HamonParticlesFeatureRenderer.prepareHamonAura(this);
            float arcRadius = size;

            for (int j = 0; j < 4; j++) {
               float arcOffset = this.random.nextFloat() * numParticles;

               for (int i = 0; i < (int)numParticles; i++) {
                  float arcSize = (float)(this.random.nextGaussian() * 360.0);
                  int theta = Math.round(((float)i + arcOffset) / numParticles * arcSize);
                  float a = Mth.sin(0.017453292F * (float)theta) * arcRadius;
                  float b = Mth.cos(0.017453292F * (float)theta) * arcRadius;
                  Vec3 offset = RotationUtil.vecPlayerToWorld(new Vec3((double)a, this.random.nextGaussian() * 0.1, (double)b), gravity);
                  clientLevel.addParticle(
                     j == 0
                        ? JUtils.chooseRandom(
                           this.random,
                           (SimpleParticleType)JParticleTypeRegistry.AURA_ARC.get(),
                           (SimpleParticleType)JParticleTypeRegistry.AURA_BLOB.get(),
                           (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(),
                           ParticleTypes.ELECTRIC_SPARK
                        )
                        : JUtils.chooseRandom(this.random, (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(), ParticleTypes.ELECTRIC_SPARK),
                     position.x + offset.x,
                     position.y + offset.y,
                     position.z + offset.z,
                     offset.x * 0.08,
                     offset.y * 0.08,
                     offset.z * 0.08
                  );
               }

               arcRadius = (float)((double)arcRadius - 0.66);
            }
         }
      }
   }

   protected void tryHit(float size, Vec3 position, Direction gravity, ServerLevel serverLevel, HamonSpec hamonSpec) {
      List<Entity> potentialHits = serverLevel.getEntities(
         this, AABB.ofSize(this.position(), (double)(size * 2.0F), (double)(size * 2.0F), (double)(size * 2.0F)), EntitySelector.NO_CREATIVE_OR_SPECTATOR
      );
      List<Entity> targets = new ArrayList<>();

      for (Entity potentialHit : potentialHits) {
         Entity entity = JUtils.getUserIfStand(potentialHit);
         if (!targets.contains(entity)) {
            targets.add(entity);
         }
      }

      boolean anyHit = false;

      for (Entity potentialHitx : targets) {
         if (potentialHitx instanceof LivingEntity) {
            LivingEntity living = (LivingEntity)potentialHitx;
            if (!potentialHitx.isPassengerOfSameVehicle(this.master)) {
               Vec3 otherPos = living.position();

               if (!(switch (gravity.getAxis()) {
                  case X -> Math.abs(otherPos.x - position.x);
                  case Y -> Math.abs(otherPos.y - position.y);
                  case Z -> Math.abs(otherPos.z - position.z);
                  default -> 1.7976931348623157E308;
               } > 0.666)) {
                  double distanceSqr = potentialHitx.distanceToSqr(position);
                  if (!(distanceSqr < ((double)size - 0.75) * ((double)size - 0.75)) && !(distanceSqr > ((double)size + 0.75) * ((double)size + 0.75))) {
                     Attacks.damageLogic(
                        serverLevel,
                        living,
                        new AttackData(
                           living.position().subtract(position).scale(0.25),
                           13,
                           StunType.LAUNCH.ordinal(),
                           false,
                           3.0F,
                           true,
                           7,
                           this.damageSource,
                           this.master,
                           CommonHitPropertyComponent.HitAnimation.LAUNCH,
                           null,
                           false,
                           false
                        )
                     );
                     if (living instanceof Enemy) {
                        this.hitEnemies.add(living.getUUID());
                     }

                     if (hamonSpec != null) {
                        hamonSpec.processTarget(living);
                     }

                     anyHit = true;
                  }
               }
            }
         }
      }

      if (anyHit) {
         this.playSound((SoundEvent)JSoundRegistry.TWOH_CHARGE.get());
      }
   }

   public void discard() {
      if (this.master instanceof ServerPlayer player) {
         JAdvancementTriggerRegistry.HAMON5.trigger(player, this.hitEnemies.size());
      }

      super.discard();
   }

   public boolean isInvulnerableTo(@NotNull DamageSource source) {
      return true;
   }

   public boolean isNoGravity() {
      return true;
   }

   public void push(@NotNull Entity entity) {
   }

   protected void pushEntities() {
   }

   public boolean isPushable() {
      return false;
   }

   public boolean canBeCollidedWith() {
      return false;
   }

   public boolean canCollideWith(@NotNull Entity entity) {
      return false;
   }

   public boolean canBeAffected(@NotNull MobEffectInstance effectInstance) {
      return false;
   }

   @NotNull
   public AABB getBoundingBoxForCulling() {
      return AABB.ofSize(this.position(), 0.0, 0.0, 0.0);
   }
}
