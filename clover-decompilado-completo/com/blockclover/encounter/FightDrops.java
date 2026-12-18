package com.blockclover.encounter;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.XpOrbTargetingEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

public final class FightDrops {
   private static final ScopedValue<Entity> LOOT = ScopedValue.newInstance();

   private FightDrops() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
         if (e.getLevel() instanceof ServerLevel && LOOT.isBound()) {
            Entity drop = e.getEntity();
            if (drop instanceof ItemEntity || drop instanceof ExperienceOrb) {
               FightGroups.inheritClaim(drop, LOOT.get());
            }
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            XpOrbTargetingEvent.class,
            e -> {
               ExperienceOrb orb = e.getXpOrb();
               if (orb.level() instanceof ServerLevel level && !FightGroups.isPublic(orb)) {
                  double radius = e.getScanDistance();
                  List<ServerPlayer> eligible = level.getEntitiesOfClass(
                     ServerPlayer.class,
                     orb.getBoundingBox().inflate(radius),
                     p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(orb) < radius * radius && FightGroups.canInteract(p, orb)
                  );
                  e.setFollowingPlayer((Player)eligible.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(orb))).orElse(null));
               }
            }
         );
   }

   public static void from(Entity victim, Runnable drop) {
      ScopedValue.where(LOOT, victim).run(drop);
   }

   public static boolean mayMerge(Entity a, Entity b) {
      return Objects.equals(FightGroups.owner(a), FightGroups.owner(b)) && FightGroups.roster(a).equals(FightGroups.roster(b));
   }

   public static boolean mayMergeOrb(ExperienceOrb orb) {
      Entity source = LOOT.isBound() ? LOOT.get() : null;
      if (source == null && FightCueOrigin.current() instanceof ExperienceOrb ticking) {
         source = ticking;
      }

      return source == null ? FightGroups.owner(orb) == null : mayMerge(source, orb);
   }
}
