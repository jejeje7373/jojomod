package net.arna.jcraft.mixin;

import java.util.Optional;
import java.util.function.Function;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EntityType.class})
public class EntityTypeMixin {
   @Unique
   private static int shouldLoadStands = 0;

   @Inject(
      method = {"create(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void doNotLoadStandEntities(CompoundTag nbt, Level world, CallbackInfoReturnable<Optional<Entity>> cir) {
      if (shouldLoadStands <= 0) {
         EntityType<?> entityType = (EntityType<?>)BuiltInRegistries.ENTITY_TYPE.get(new ResourceLocation(nbt.getString("id")));
         if (StandTypeUtil.streamEntityTypes().toList().contains(entityType)) {
            cir.setReturnValue(Optional.empty());
         }
      }
   }

   @Inject(
      method = {"lambda$loadEntityRecursive$7(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;Ljava/util/function/Function;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/entity/Entity;"},
      at = {@At("HEAD")}
   )
   private static void doLoadStandsWhenLoadingArmorStandPre(
      CompoundTag nbtCompound, Level world, Function<Entity, Entity> function, Entity entity, CallbackInfoReturnable<Entity> cir
   ) {
      if (entity instanceof ArmorStand) {
         shouldLoadStands = Math.max(1, shouldLoadStands + 1);
      }
   }

   @Inject(
      method = {"lambda$loadEntityRecursive$7(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;Ljava/util/function/Function;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/entity/Entity;"},
      at = {@At("RETURN")}
   )
   private static void doLoadStandsWhenLoadingArmorStandPost(
      CompoundTag nbtCompound, Level world, Function<Entity, Entity> function, Entity entity, CallbackInfoReturnable<Entity> cir
   ) {
      if (entity instanceof ArmorStand) {
         shouldLoadStands--;
      }
   }
}
