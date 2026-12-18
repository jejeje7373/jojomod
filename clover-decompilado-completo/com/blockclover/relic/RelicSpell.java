package com.blockclover.relic;

import java.util.Collection;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

public interface RelicSpell {
   String moveId();

   default void onRegister() {
   }

   default void onRunEntitiesDropped(Collection<UUID> ids) {
   }

   default boolean blocksRelicCast(ServerPlayer player) {
      return false;
   }

   default boolean canStart(LivingEntity caster) {
      return true;
   }

   default boolean canRelease(RelicCast cast) {
      return true;
   }

   default void start(RelicCast cast) {
   }

   default void tick(RelicCast cast, int age) {
   }

   default void lock(RelicCast cast) {
   }

   default void release(RelicCast cast) {
   }

   default void press(RelicCast cast) {
   }

   default void end(RelicCast cast, EndReason reason) {
   }
}
