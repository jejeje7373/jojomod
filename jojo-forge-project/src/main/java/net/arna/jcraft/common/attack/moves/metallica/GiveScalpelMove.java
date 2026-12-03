package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;

public final class GiveScalpelMove extends AbstractMove<GiveScalpelMove, MetallicaEntity> {
   public GiveScalpelMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<GiveScalpelMove> getMoveType() {
      return GiveScalpelMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      if (user instanceof ServerPlayer playerEntity) {
         playerEntity.addItem(((Item)JItemRegistry.SCALPEL.get()).getDefaultInstance());
         attacker.drainIron(5.0F);
      }

      return Set.of();
   }

   @NonNull
   protected GiveScalpelMove getThis() {
      return this;
   }

   @NonNull
   public GiveScalpelMove copy() {
      return this.copyExtras(new GiveScalpelMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static final class Type extends AbstractMove.Type<GiveScalpelMove> {
      public static final GiveScalpelMove.Type INSTANCE = new GiveScalpelMove.Type();

      @NotNull
      @Override
      protected App<Mu<GiveScalpelMove>, GiveScalpelMove> buildCodec(Instance<GiveScalpelMove> instance) {
         return this.baseDefault(instance, GiveScalpelMove::new);
      }
   }
}
