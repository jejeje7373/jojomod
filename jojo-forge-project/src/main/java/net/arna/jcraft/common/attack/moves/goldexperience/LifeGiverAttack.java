package net.arna.jcraft.common.attack.moves.goldexperience;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.entity.GEButterflyEntity;
import net.arna.jcraft.common.entity.GEFrogEntity;
import net.arna.jcraft.common.entity.GESnakeEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public final class LifeGiverAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<LifeGiverAttack<A>, A> {
   private LifeGiverAttack.LifeGiverType typeToSummon;

   public LifeGiverAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<LifeGiverAttack<A>> getMoveType() {
      return LifeGiverAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      ItemStack item = user.getOffhandItem();
      if (item.isEmpty()) {
         item = user.getMainHandItem();
      }

      if (item.isEmpty()) {
         return Set.of();
      } else {
         LivingEntity animal = null;
         ItemStack animalItem = item.copy();
         animalItem.setCount(1);
         switch (this.typeToSummon) {
            case SNAKE:
               if (item.getMaxStackSize() <= 1) {
                  return Set.of();
               }

               GESnakeEntity snake = new GESnakeEntity((EntityType<? extends TamableAnimal>)JEntityTypeRegistry.GE_SNAKE.get(), baseEntity.level());
               if (user instanceof Player playerEntity) {
                  snake.tame(playerEntity);
               } else {
                  snake.setTame(true);
                  snake.setOwnerUUID(user.getUUID());
               }

               animal = snake;
               break;
            case FROG:
               if (item.getMaxStackSize() <= 1) {
                  return Set.of();
               }

               GEFrogEntity frog = new GEFrogEntity((EntityType<? extends Animal>)JEntityTypeRegistry.GE_FROG.get(), baseEntity.level());
               frog.setMaster(user);
               animal = frog;
               break;
            case BUTTERFLY:
               GEButterflyEntity butterfly = new GEButterflyEntity(
                  (EntityType<? extends FlyingMob>)JEntityTypeRegistry.GE_BUTTERFLY.get(), baseEntity.level()
               );
               butterfly.setMaster(user);
               animal = butterfly;
               break;
            default:
               JCraft.LOGGER.error("Attempted to create Life Giver entity with invalid LifeGiverType: {}", this);
         }

         if (animal == null) {
            JCraft.LOGGER.error("Failed to create animal of type {} from item {}", this.typeToSummon, animalItem);
            return Set.of();
         } else {
            if (!(user instanceof Player player) || !player.getAbilities().instabuild) {
               item.shrink(1);
            }

            animal.moveTo(baseEntity.getX(), baseEntity.getY() + 0.5, baseEntity.getZ(), baseEntity.getYRot(), baseEntity.getXRot());
            animal.setItemInHand(InteractionHand.MAIN_HAND, animalItem);
            baseEntity.level().addFreshEntity(animal);
            return Set.of();
         }
      }
   }

   @NonNull
   protected LifeGiverAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LifeGiverAttack<A> copy() {
      return this.copyExtras(new LifeGiverAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public void setTypeToSummon(LifeGiverAttack.LifeGiverType typeToSummon) {
      this.typeToSummon = typeToSummon;
   }

   public static enum LifeGiverType {
      SNAKE,
      FROG,
      BUTTERFLY;
   }

   public static class Type extends AbstractMove.Type<LifeGiverAttack<?>> {
      public static final LifeGiverAttack.Type INSTANCE = new LifeGiverAttack.Type();

      @NotNull
      @Override
      protected App<Mu<LifeGiverAttack<?>>, LifeGiverAttack<?>> buildCodec(Instance<LifeGiverAttack<?>> instance) {
         return this.baseDefault(instance, LifeGiverAttack::new);
      }
   }
}
