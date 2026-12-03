package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.item.AuMockItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

public final class ItemPlaceMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<ItemPlaceMove<A>, A> {
   private static final List<ItemStack> placeableStacks = List.of(
      Items.STICK.getDefaultInstance(), Items.COBBLESTONE.getDefaultInstance(), Items.DEAD_BUSH.getDefaultInstance(), Items.APPLE.getDefaultInstance(), Items.OAK_SAPLING.getDefaultInstance()
   );
   private boolean placingFirstStack = true;
   private ItemStack placing;

   public ItemPlaceMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<ItemPlaceMove<A>> getMoveType() {
      return ItemPlaceMove.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity baseEntity = attacker.getBaseEntity();
      if (this.placingFirstStack) {
         this.placing = placeableStacks.get(baseEntity.getRandom().nextInt(placeableStacks.size()));
      }

      baseEntity.setItemSlot(EquipmentSlot.OFFHAND, this.placing.copy());
      this.placingFirstStack = !this.placingFirstStack;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      ItemStack offHandStack = baseEntity.getOffhandItem();
      ItemEntity item = new ItemEntity(
         baseEntity.level(),
         baseEntity.getX(),
         baseEntity.getY() + 0.2,
         baseEntity.getZ(),
         AuMockItem.createMockStack(this.placing),
         0.0,
         0.0,
         0.0
      );
      item.setPickUpDelay(200);
      baseEntity.level().addFreshEntity(item);
      offHandStack.shrink(1);
      return Set.of();
   }

   @NonNull
   protected ItemPlaceMove<A> getThis() {
      return this;
   }

   @NonNull
   public ItemPlaceMove<A> copy() {
      return this.copyExtras(new ItemPlaceMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<ItemPlaceMove<?>> {
      public static final ItemPlaceMove.Type INSTANCE = new ItemPlaceMove.Type();

      @NotNull
      @Override
      protected App<Mu<ItemPlaceMove<?>>, ItemPlaceMove<?>> buildCodec(Instance<ItemPlaceMove<?>> instance) {
         return this.baseDefault(instance, ItemPlaceMove::new);
      }
   }
}
