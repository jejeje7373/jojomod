package net.arna.jcraft.common.entity.projectile;

import java.util.Set;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.util.JExplosionModifier;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.level.GameRules.BooleanValue;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class AerobombProjectile extends AbstractArrow {
   public AerobombProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.AEROBOMB.get(), level);
   }

   protected boolean tryPickup(Player player) {
      return false;
   }

   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   protected void onHitBlock(BlockHitResult result) {
      this.mayExplode();
   }

   protected void onHitEntity(EntityHitResult result) {
      this.mayExplode();
   }

   protected void mayExplode() {
      if (this.level() instanceof ServerLevel serverLevel) {
         this.playSound((SoundEvent)JSoundRegistry.AS_BOMB_LAND.get());
         boolean mayAlter = JUtils.mayAlter(serverLevel, this.getOwner() instanceof LivingEntity ? (LivingEntity)this.getOwner() : null, this.getOnPos(), null);
         boolean griefing = ((BooleanValue)serverLevel.getGameRules().getRule(JCraft.STAND_GRIEFING)).get();
         JUtils.explode(
            this.level(),
            this,
            this.getX(),
            this.getY(),
            this.getZ(),
            4.0F,
            JExplosionModifier.builder()
               .particle((SimpleParticleType)JParticleTypeRegistry.BOOM_1.get())
               .blockInteraction(griefing && mayAlter ? BlockInteraction.DESTROY : BlockInteraction.KEEP)
               .particleVelocity(Vec3.ZERO)
               .noDamage()
               .build()
         );
         Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), this.position(), 4.0, e -> true);
         Entity owner = this.getOwner();
         StandEntity<?, ?> ownerStand = owner instanceof LivingEntity livingOwner ? JUtils.getStand(livingOwner) : null;
         DamageSource damageSource = ownerStand == null ? this.level().damageSources().explosion(owner, this) : JDamageSources.stand(ownerStand);

         for (LivingEntity living : hurt) {
            if (living != owner && !(living instanceof StandEntity)) {
               Vec3 kbVec = JUtils.getEyePos(living).subtract(this.position()).normalize();
               Attacks.damageLogic(this.level(), living, kbVec, 2, 3, true, 12.0F, false, 4, damageSource, owner, null);
               living.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
            }
         }

         this.discard();
      }
   }
}
