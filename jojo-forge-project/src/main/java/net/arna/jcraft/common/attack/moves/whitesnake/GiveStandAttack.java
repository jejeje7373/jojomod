package net.arna.jcraft.common.attack.moves.whitesnake;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.item.StandDiscItem;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class GiveStandAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<GiveStandAttack<A>, A> {
   public GiveStandAttack(int cooldown, int windup, int duration, float moveDistance, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, 0.0F, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<GiveStandAttack<A>> getMoveType() {
      return GiveStandAttack.Type.INSTANCE.cast();
   }

   @Override
   public boolean conditionsMet(A attacker) {
      return !attacker.hasUser() ? false : super.conditionsMet(attacker) && attacker.getUserOrThrow().getOffhandItem().getItem() == JItemRegistry.STAND_DISC.get();
   }

   @Override
   public void onInitiate(A attacker) {
      attacker.getBaseEntity().setItemSlot(EquipmentSlot.OFFHAND, attacker.getUserOrThrow().getOffhandItem());
      attacker.getUserOrThrow().setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
      super.onInitiate(attacker);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      ItemStack itemStack = baseEntity.getOffhandItem();
      boolean[] consumed = new boolean[]{false};
      super.perform(attacker, user).stream().findFirst().ifPresent(target -> {
         if (!target.getType().is(JTagRegistry.CAN_NEVER_HAVE_STAND) && itemStack.is((Item)JItemRegistry.STAND_DISC.get())) {
            int itemSkin = 0;
            CompoundTag data = itemStack.getOrCreateTag();
            CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(target);
            if (standData.getType() == null) {
               StandType itemStand = StandDiscItem.getStandType(itemStack);
               if (itemStand != null) {
                  if (data.contains("Skin", 3)) {
                     itemSkin = data.getInt("Skin");
                  }

                  standData.setTypeAndSkin(itemStand, itemSkin, false);
                  StandEntity<?, ?> stand = standData.getStand();
                  if (stand != null) {
                     stand.discard();
                  }

                  JCraft.summon(target.level(), target);
                  consumed[0] = true;
               }
            }
         }
      });
      attacker.getUserOrThrow().setItemSlot(EquipmentSlot.OFFHAND, consumed[0] ? ItemStack.EMPTY : itemStack);
      baseEntity.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
      return Set.of();
   }

   @NonNull
   protected GiveStandAttack<A> getThis() {
      return this;
   }

   @NonNull
   public GiveStandAttack<A> copy() {
      return this.copyExtras(
         new GiveStandAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<GiveStandAttack<?>> {
      public static final GiveStandAttack.Type INSTANCE = new GiveStandAttack.Type();

      @NonNull
      @Override
      protected App<Mu<GiveStandAttack<?>>, GiveStandAttack<?>> buildCodec(Instance<GiveStandAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset()
            )
            .apply(instance, this.applyAttackExtras(GiveStandAttack::new));
      }
   }
}
