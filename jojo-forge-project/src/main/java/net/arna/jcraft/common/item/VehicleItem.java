package net.arna.jcraft.common.item;

import lombok.NonNull;
import net.arna.jcraft.common.entity.vehicle.AbstractGroundVehicleEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class VehicleItem<T extends AbstractGroundVehicleEntity> extends Item {
   public static final int PLACEMENT_COOLDOWN = 10;
   private final VehicleItem.VehicleCreator<T> creator;

   public VehicleItem(Properties properties, VehicleItem.VehicleCreator<T> creator) {
      super(properties);
      this.creator = creator;
   }

   public boolean create(@NonNull Level level, @Nullable Player owner, @NonNull Vec3 position, @NonNull ItemStack itemStack) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (position == null) {
         throw new NullPointerException("position is marked non-null but is null");
      } else if (itemStack == null) {
         throw new NullPointerException("itemStack is marked non-null but is null");
      } else if (level.isClientSide) {
         return false;
      } else {
         boolean hasOwner = owner != null;
         T vehicle = this.creator.create(level, owner);
         vehicle.setPos(position);
         if (hasOwner) {
            vehicle.setXRot(owner.getXRot());
         }

         if (level.addFreshEntity(vehicle)) {
            if (hasOwner) {
               owner.getCooldowns().addCooldown(this, 10);
               itemStack.shrink(1);
            }

            return true;
         } else {
            return false;
         }
      }
   }

   public InteractionResult useOn(UseOnContext context) {
      return this.create(context.getLevel(), context.getPlayer(), context.getClickLocation(), context.getItemInHand()) ? InteractionResult.CONSUME : InteractionResult.PASS;
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
      ItemStack itemStack = player.getItemInHand(usedHand);
      return this.create(level, player, player.position(), itemStack)
         ? InteractionResultHolder.consume(itemStack)
         : InteractionResultHolder.pass(itemStack);
   }

   @FunctionalInterface
   public interface VehicleCreator<T> {
      T create(Level var1, Entity var2);
   }
}
