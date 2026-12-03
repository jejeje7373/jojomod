package net.arna.jcraft.common.attack.moves.hamon;

import com.google.common.collect.Multimap;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Collection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public final class ImproviserAttack extends AbstractSimpleAttack<ImproviserAttack, HamonSpec> {
   public static final float CHARGE_COST = 6.0F;

   public ImproviserAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<ImproviserAttack> getMoveType() {
      return ImproviserAttack.Type.INSTANCE;
   }

   public boolean conditionsMet(HamonSpec attacker) {
      return !super.conditionsMet(attacker) ? false : attacker.getUser().getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof TieredItem;
   }

   public void onInitiate(HamonSpec attacker) {
      super.onInitiate(attacker);
      attacker.drainCharge(6.0F);
      attacker.setUseHamonNext(false);
   }

   public void tick(HamonSpec attacker) {
      super.tick(attacker);
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      ItemStack mainStack = user.getMainHandItem();
      Multimap<Attribute, AttributeModifier> modifiers = mainStack.getAttributeModifiers(EquipmentSlot.MAINHAND);
      float damage = (float)applyAttributeModifiers(1.0, modifiers.get(Attributes.ATTACK_DAMAGE));
      this.withDamage(damage);
      float knockback = (float)applyAttributeModifiers(1.25, modifiers.get(Attributes.ATTACK_KNOCKBACK));
      this.withKnockback(knockback);
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (JUtils.getSpec(user) instanceof HamonSpec hamonSpec) {
         for (LivingEntity target : targets) {
            hamonSpec.processTarget(target);
            EnchantmentHelper.doPostDamageEffects(user, target);
            int fireLevel = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FIRE_ASPECT, mainStack);
            if (fireLevel > 0) {
               target.setSecondsOnFire(fireLevel * 4);
            }
         }
      }

      return targets;
   }

   public static double applyAttributeModifiers(double baseValue, Collection<AttributeModifier> modifiers) {
      double add = 0.0;
      double multBase = 0.0;
      double multTotal = 1.0;

      for (AttributeModifier mod : modifiers) {
         double amt = mod.getAmount();
         switch (mod.getOperation()) {
            case ADDITION:
               add += amt;
               break;
            case MULTIPLY_BASE:
               multBase += amt;
               break;
            case MULTIPLY_TOTAL:
               multTotal *= 1.0 + amt;
         }
      }

      return (baseValue + add) * (1.0 + multBase) * multTotal;
   }

   @NonNull
   protected ImproviserAttack getThis() {
      return this;
   }

   @NonNull
   public ImproviserAttack copy() {
      return this.copyExtras(
         new ImproviserAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<ImproviserAttack> {
      public static final ImproviserAttack.Type INSTANCE = new ImproviserAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ImproviserAttack>, ImproviserAttack> buildCodec(Instance<ImproviserAttack> instance) {
         return this.attackDefault(instance, ImproviserAttack::new);
      }
   }
}
