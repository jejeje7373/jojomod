package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.common.entity.stand.D4CEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;

public final class GiveGunMove extends AbstractMove<GiveGunMove, D4CEntity> {
   public GiveGunMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<GiveGunMove> getMoveType() {
      return GiveGunMove.Type.INSTANCE;
   }

   public void onInitiate(D4CEntity attacker) {
      super.onInitiate(attacker);
      attacker.equipRevolver();
   }

   @NonNull
   public Set<LivingEntity> perform(D4CEntity attacker, LivingEntity user) {
      if (user instanceof ServerPlayer playerEntity) {
         playerEntity.addItem(((Item)JItemRegistry.FV_REVOLVER.get()).getDefaultInstance());
         attacker.getMainHandItem().shrink(1);
      }

      return Set.of();
   }

   @NonNull
   protected GiveGunMove getThis() {
      return this;
   }

   @NonNull
   public GiveGunMove copy() {
      return this.copyExtras(new GiveGunMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<GiveGunMove> {
      public static final GiveGunMove.Type INSTANCE = new GiveGunMove.Type();

      @NotNull
      @Override
      protected App<Mu<GiveGunMove>, GiveGunMove> buildCodec(Instance<GiveGunMove> instance) {
         return this.baseDefault(instance, GiveGunMove::new);
      }
   }
}
