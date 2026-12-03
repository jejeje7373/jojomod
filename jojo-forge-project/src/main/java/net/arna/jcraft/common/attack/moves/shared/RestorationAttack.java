package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JRecipeRegistry;
import net.arna.jcraft.common.recipe.CrazyDiamondRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class RestorationAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<RestorationAttack<A>, A> {
   public RestorationAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   public static <A extends IAttacker<? extends A, ?>> RestorationAttack<A> lightAttack(
      int windup, int duration, float moveDistance, float damage, int stun, float knockback, float offset
   ) {
      return new RestorationAttack<A>(duration + stun, windup, duration, moveDistance, damage, stun, 1.5F, knockback, offset).noLoopPrevention();
   }

   @NotNull
   @Override
   public MoveType<RestorationAttack<A>> getMoveType() {
      return RestorationAttack.Type.INSTANCE.cast();
   }

   @Override
   protected void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      if (attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         Level level = user.level();

         for (AABB box : boxes) {
            Vec3 center = box.getCenter();
            BlockPos pos = BlockPos.containing(center.x(), center.y(), center.z());
            Block oldBlock = level.getBlockState(pos).getBlock();
            Container blockContainer = new SimpleContainer(new ItemStack[]{new ItemStack(oldBlock)});
            Optional<CrazyDiamondRecipe> recipe = level.getRecipeManager().getRecipeFor((RecipeType)JRecipeRegistry.CD_TYPE.get(), blockContainer, level);
            if (!recipe.isEmpty()) {
               ItemStack result = recipe.get().assemble(blockContainer, level.registryAccess());
               if (result.getItem() instanceof BlockItem blockItem) {
                  level.setBlockAndUpdate(pos, blockItem.getBlock().defaultBlockState());
               }
            }
         }
      }
   }

   @NonNull
   protected RestorationAttack<A> getThis() {
      return this;
   }

   @NonNull
   public RestorationAttack<A> copy() {
      return this.copyExtras(
         new RestorationAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<RestorationAttack<?>> {
      public static final RestorationAttack.Type INSTANCE = new RestorationAttack.Type();

      @NotNull
      @Override
      protected App<Mu<RestorationAttack<?>>, RestorationAttack<?>> buildCodec(Instance<RestorationAttack<?>> instance) {
         return this.attackDefault(instance, RestorationAttack::new);
      }
   }
}
