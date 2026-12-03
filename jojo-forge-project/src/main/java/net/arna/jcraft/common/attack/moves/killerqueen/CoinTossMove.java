package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class CoinTossMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<CoinTossMove<A>, A> {
   private WeakReference<ItemEntity> coin = new WeakReference<>(null);

   public CoinTossMove(int cooldown) {
      super(cooldown, 0, 0, 1.0F);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<CoinTossMove<A>> getMoveType() {
      return CoinTossMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      ItemEntity coin = this.coin.get();
      Vec3 lookVec = user.getLookAngle().scale(0.75);
      if (coin != null) {
         coin.discard();
      }

      coin = new ItemEntity(
         attacker.getBaseEntity().level(),
         user.getX(),
         user.getY() + (double)(user.getBbHeight() * 2.0F / 3.0F),
         user.getZ(),
         new ItemStack((ItemLike)JItemRegistry.KQ_COIN.get(), 1),
         lookVec.x,
         lookVec.y,
         lookVec.z
      );
      coin.setNeverPickUp();
      attacker.getBaseEntity().level().addFreshEntity(coin);
      JComponentPlatformUtils.getBombTracker(user).getMainBomb().setBomb(coin);
      attacker.getBaseEntity().playSound((SoundEvent)JSoundRegistry.COIN_TOSS.get(), 1.0F, 1.0F);
      this.coin = new WeakReference<>(coin);
      return Set.of();
   }

   @NonNull
   protected CoinTossMove<A> getThis() {
      return this;
   }

   @NonNull
   public CoinTossMove<A> copy() {
      return this.copyExtras(new CoinTossMove<>(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<CoinTossMove<?>> {
      public static final CoinTossMove.Type INSTANCE = new CoinTossMove.Type();

      @NotNull
      @Override
      protected App<Mu<CoinTossMove<?>>, CoinTossMove<?>> buildCodec(Instance<CoinTossMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(CoinTossMove::new));
      }
   }
}
