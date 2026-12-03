package net.arna.jcraft.common.events;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import java.util.List;
import lombok.NonNull;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public interface JBlockEvents<T> {
   Event<JBlockEvents.BeforeSet> BEFORE_SET = EventFactory.createEventResult(new JBlockEvents.BeforeSet[0]);
   Event<JBlockEvents.BeforeBlockLoot> BEFORE_BLOCK_LOOT = EventFactory.createEventResult(new JBlockEvents.BeforeBlockLoot[0]);
   Event<JBlockEvents.AfterExplosion> AFTER_EXPLOSION = EventFactory.createEventResult(new JBlockEvents.AfterExplosion[0]);

   void add(T var1);

   public interface AfterExplosion {
      EventResult exploded(@NonNull Level var1, @NonNull BlockPos var2, @NonNull Explosion var3);
   }

   public interface BeforeBlockLoot {
      EventResult processBlockLoot(
         @NonNull List<ItemStack> var1, @NonNull BlockState var2, @NonNull ServerLevel var3, @NonNull BlockPos var4, @Nullable BlockEntity var5
      );
   }

   public interface BeforeSet {
      EventResult setBlock(@NonNull BlockPos var1, @NonNull BlockState var2, @NonNull BlockState var3, @NonNull Level var4);
   }
}
