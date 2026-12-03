package net.arna.jcraft.common.attack.actions;

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.common.util.JCodecUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public class EffectAction extends MoveAction<EffectAction, IAttacker<?, ?>> {
   private final List<Supplier<MobEffectInstance>> effects;

   public static EffectAction inflict(MobEffect effect, int duration, int amplifier) {
      return inflict(new MobEffectInstance(effect, duration, amplifier));
   }

   public static EffectAction inflict(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible) {
      return inflict(new MobEffectInstance(effect, duration, amplifier, ambient, visible));
   }

   public static EffectAction inflict(MobEffect effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon) {
      return inflict(new MobEffectInstance(effect, duration, amplifier, ambient, visible, showIcon));
   }

   public static EffectAction inflict(Supplier<MobEffect> effect, int duration, int amplifier) {
      return inflict((Supplier<MobEffectInstance>)(() -> new MobEffectInstance(effect.get(), duration, amplifier)));
   }

   public static EffectAction inflict(Supplier<MobEffect> effect, int duration, int amplifier, boolean ambient, boolean visible) {
      return inflict((Supplier<MobEffectInstance>)(() -> new MobEffectInstance(effect.get(), duration, amplifier, ambient, visible)));
   }

   public static EffectAction inflict(Supplier<MobEffect> effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon) {
      return inflict((Supplier<MobEffectInstance>)(() -> new MobEffectInstance(effect.get(), duration, amplifier, ambient, visible, showIcon)));
   }

   public static EffectAction inflict(MobEffectInstance effect) {
      return new EffectAction.SingleEffectAction(() -> effect);
   }

   public static EffectAction inflict(MobEffectInstance... effects) {
      return (EffectAction)(effects.length == 1
         ? new EffectAction.SingleEffectAction(Suppliers.memoize(() -> effects[0]))
         : new EffectAction(Stream.of(effects).<Supplier<MobEffectInstance>>map(inst -> () -> inst).toList()));
   }

   public static EffectAction inflict(Supplier<MobEffectInstance> effect) {
      return new EffectAction.SingleEffectAction(effect);
   }

   public static EffectAction inflict(Collection<Supplier<MobEffectInstance>> effects) {
      return (EffectAction)(effects.size() == 1
         ? new EffectAction.SingleEffectAction(effects.iterator().next())
         : new EffectAction(ImmutableList.copyOf(effects)));
   }

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      for (LivingEntity target : targets) {
         this.effects.stream().map(Supplier::get).map(MobEffectInstance::new).forEach(target::addEffect);
      }
   }

   @NonNull
   @Override
   public MoveActionType<EffectAction> getType() {
      return EffectAction.Type.INSTANCE;
   }

   public List<Supplier<MobEffectInstance>> getEffects() {
      return this.effects;
   }

   private EffectAction(List<Supplier<MobEffectInstance>> effects) {
      this.effects = effects;
   }

   private static class SingleEffectAction extends EffectAction {
      private final Supplier<MobEffectInstance> effect;

      public SingleEffectAction(Supplier<MobEffectInstance> effect) {
         super(ImmutableList.of(effect));
         this.effect = effect;
      }

      @Override
      public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
         for (LivingEntity target : targets) {
            target.addEffect(new MobEffectInstance(this.effect.get()));
         }
      }
   }

   public static class Type extends MoveActionType<EffectAction> {
      public static final EffectAction.Type INSTANCE = new EffectAction.Type();

      @Override
      public Codec<EffectAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(
                     this.runMoment(),
                     JCodecUtils.MOB_EFFECT_INSTANCE_CODEC.listOf().fieldOf("effects").forGetter(a -> a.getEffects().stream().map(Supplier::get).toList())
                  )
                  .apply(instance, this.apply(effects -> EffectAction.inflict(effects.toArray(MobEffectInstance[]::new))))
         );
      }
   }
}
