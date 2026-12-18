package com.blockclover.npc;

import com.blockclover.encounter.FightGroups;
import com.blockclover.worldevent.EventBattle;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public interface CloverFighter {
   Set<String> NAMED = Set.of(
      "bandit",
      "bandit_leader",
      "chain_bandit",
      "boar_matriarch",
      "fighter_asta",
      "fighter_yuno",
      "hage_camp_ember",
      "hage_camp_gale",
      "hage_fence_prowler",
      "hage_ridge_wolf",
      "hage_rush_matriarch",
      "hage_den_bobcat"
   );

   @Nullable
   UUID storyOwner();

   void setStoryOwner(@Nullable UUID var1);

   default boolean sharesSpace(Entity other) {
      if (this instanceof LivingEntity source && other instanceof LivingEntity target && !EventBattle.allows(source, target)) {
         return false;
      } else if (!FightGroups.isPublic((Entity)this)) {
         return FightGroups.canInteract((Entity)this, other);
      } else {
         UUID owner = this.storyOwner();
         if (owner == null) {
            return true;
         } else {
            return other instanceof Player player
               ? owner.equals(player.getUUID())
               : !(other instanceof CloverFighter fighter && fighter.storyOwner() != null && !owner.equals(fighter.storyOwner()));
         }
      }
   }

   @Nullable
   FighterBrain brain();

   void setBrain(@Nullable FighterBrain var1);

   static Component name(String npcId, Component type) {
      return (Component)(NAMED.contains(npcId) ? Component.translatable("blockclover.fighter." + npcId) : type);
   }
}
