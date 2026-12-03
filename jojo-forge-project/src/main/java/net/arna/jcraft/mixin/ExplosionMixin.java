package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.arna.jcraft.common.events.JBlockEvents;
import net.arna.jcraft.common.util.IJExplosion;
import net.arna.jcraft.common.util.JExplosionModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams.Builder;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({Explosion.class})
public class ExplosionMixin implements IJExplosion {
   @Shadow
   @Final
   private Level level;
   @Unique
   private JExplosionModifier modifier;

   @Override
   public void jcraft$setModifier(JExplosionModifier modifier) {
      this.modifier = modifier;
   }

   @WrapOperation(
      method = {"finalizeExplosion", "interactsWithBlocks"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/world/level/Explosion;blockInteraction:Lnet/minecraft/world/level/Explosion$BlockInteraction;",
         opcode = 180
      )}
   )
   private BlockInteraction jcraft$overrideBlockInteraction(Explosion instance, Operation<BlockInteraction> original) {
      return this.modifier != null && this.modifier.getBlockInteraction() != null
         ? this.modifier.getBlockInteraction()
         : (BlockInteraction)original.call(new Object[]{instance});
   }

   @ModifyExpressionValue(
      method = {"finalizeExplosion"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/world/level/Explosion;fire:Z",
         opcode = 180
      )}
   )
   private boolean jcraft$overrideCreateFire(boolean original) {
      return this.modifier != null && this.modifier.getCreateFire() != null ? this.modifier.getCreateFire() : original;
   }

   @ModifyVariable(
      method = {"finalizeExplosion"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private boolean jcraft$overrideParticlesArgument(boolean particles) {
      return particles || this.modifier != null && this.modifier.getParticle() != null;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      require = 2
   )
   private ParticleOptions jcraft$overrideParticleEffect(ParticleOptions particle) {
      return (ParticleOptions)(this.modifier != null && this.modifier.getParticle() != null ? this.modifier.getParticle() : particle);
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      require = 2,
      index = 4
   )
   private double jcraft$overrideParticleVelocityX(double x) {
      return this.modifier != null && this.modifier.getParticleVelocity() != null ? this.modifier.getParticleVelocity().x : x;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      require = 2,
      index = 5
   )
   private double jcraft$overrideParticleVelocityY(double y) {
      return this.modifier != null && this.modifier.getParticleVelocity() != null ? this.modifier.getParticleVelocity().y : y;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      require = 2,
      index = 6
   )
   private double jcraft$overrideParticleVelocityZ(double z) {
      return this.modifier != null && this.modifier.getParticleVelocity() != null ? this.modifier.getParticleVelocity().z : z;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"
      )
   )
   private SoundEvent jcraft$overrideSound(SoundEvent sound) {
      return this.modifier != null && this.modifier.getSound() != null ? this.modifier.getSound() : sound;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"
      )
   )
   private SoundSource jcraft$overrideSoundCategory(SoundSource category) {
      return this.modifier != null && this.modifier.getSoundCategory() != null ? this.modifier.getSoundCategory() : category;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"
      ),
      index = 5
   )
   private float jcraft$overrideVolume(float volume) {
      return this.modifier != null && this.modifier.getVolumeGetter() != null ? this.modifier.getVolumeGetter().apply(this.level.random) : volume;
   }

   @ModifyArg(
      method = {"finalizeExplosion"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"
      ),
      index = 6
   )
   private float jcraft$overridePitch(float pitch) {
      return this.modifier != null && this.modifier.getPitchGetter() != null ? this.modifier.getPitchGetter().apply(this.level.random) : pitch;
   }

   @WrapOperation(
      method = {"finalizeExplosion"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/block/state/BlockState;getDrops(Lnet/minecraft/world/level/storage/loot/LootParams$Builder;)Ljava/util/List;"
      )}
   )
   private List<ItemStack> jcraft$processBlockLoot(BlockState state, Builder builder, Operation<List<ItemStack>> original) {
      List<ItemStack> loot = (List<ItemStack>)original.call(new Object[]{state, builder});
      if (this.level instanceof ServerLevel serverLevel) {
         ((JBlockEvents.BeforeBlockLoot)JBlockEvents.BEFORE_BLOCK_LOOT.invoker())
            .processBlockLoot(
               loot,
               state,
               serverLevel,
               BlockPos.containing((Position)builder.getParameter(LootContextParams.ORIGIN)),
               (BlockEntity)builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY)
            );
         return loot;
      } else {
         return loot;
      }
   }

   @WrapOperation(
      method = {"explode"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;ignoreExplosion()Z"
      )}
   )
   private boolean jcraft$checkHurtPredicate(Entity instance, Operation<Boolean> original) {
      return (Boolean)original.call(new Object[]{instance})
         || this.modifier != null && this.modifier.getHurtFilter() != null && !this.modifier.getHurtFilter().test(instance);
   }
}
