package com.blockclover.encounter;

import com.blockclover.combat.EnemyFights;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.jspecify.annotations.Nullable;

final class FightArenas {
   private static final Map<UUID, Set<Entity>> BOSSES = new HashMap<>();
   private static final Map<ServerPlayer, FightArenas.Arena> NEARBY = new IdentityHashMap<>();
   private static final Map<ServerPlayer, Set<Entity>> ADMITTED = new IdentityHashMap<>();

   private FightArenas() {
   }

   static void register() {
      IEventBus bus = NeoForge.EVENT_BUS;
      bus.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, e -> {
         if (e.getLevel() instanceof ServerLevel && e.getEntity() instanceof ServerPlayer p) {
            FightVisibility.updateParty(p);
         }
      });
      bus.addListener(EntityLeaveLevelEvent.class, e -> {
         if (e.getLevel() instanceof ServerLevel) {
            FightClaim claim = (FightClaim)e.getEntity().getExistingDataOrNull(FightGroups.CLAIM);
            if (claim != null) {
               replace(e.getEntity(), claim, FightClaim.PUBLIC);
            }

            if (e.getEntity() instanceof ServerPlayer p) {
               clear(p);
            }
         }
      });
      bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            update(p);
         }
      });
      bus.addListener(Post.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            update(p);
         }
      });
      bus.addListener(Unload.class, e -> {
         if (e.getLevel() instanceof ServerLevel level) {
            BOSSES.values().removeIf(set -> {
               set.removeIf(entity -> entity.level() == level);
               return set.isEmpty();
            });
            ADMITTED.keySet().removeIf(p -> p.level() == level);
            NEARBY.keySet().removeIf(p -> {
               if (p.level() != level) {
                  return false;
               } else {
                  FightVisibility.member(p).blockclover$setAdmission(null, null, null);
                  return true;
               }
            });
         }
      });
   }

   static void trackingStarted(Entity entity) {
      if (entity.level() instanceof ServerLevel) {
         FightClaim claim = (FightClaim)entity.getExistingDataOrNull(FightGroups.CLAIM);
         if (claim != null) {
            replace(entity, FightClaim.PUBLIC, claim);
         }
      }
   }

   static void replace(Entity npc, FightClaim old, FightClaim next) {
      if (old.arena().isPresent() && next.arena().isEmpty()) {
         EnemyFights.endBoss(npc);
      }

      FightGroups.indexSiteActor(npc, old, next);
      if (old.arena().isPresent()) {
         for (UUID member : old.members()) {
            Set<Entity> live = BOSSES.get(member);
            if (live != null && live.remove(npc) && live.isEmpty()) {
               BOSSES.remove(member);
            }
         }
      }

      if (next.arena().isPresent()) {
         for (UUID memberx : next.members()) {
            BOSSES.computeIfAbsent(memberx, idx -> new LinkedHashSet<>()).add(npc);
         }
      }

      if (npc.level() instanceof ServerLevel level) {
         LinkedHashSet<UUID> affected = new LinkedHashSet<>();
         if (old.arena().isPresent()) {
            affected.addAll(old.members());
         }

         if (next.arena().isPresent()) {
            affected.addAll(next.members());
         }

         for (UUID id : affected) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
               update(player, admitted(player, npc) && !old.members().equals(next.members()));
            }
         }
      }
   }

   static boolean admitted(ServerPlayer player) {
      return FightVisibility.member(player).blockclover$admittedBoss() != null;
   }

   @Nullable
   static Vec3 admittedCenter(ServerPlayer player) {
      Entity boss = FightVisibility.member(player).blockclover$admittedBoss();
      return boss == null ? null : FightVisibility.claim(boss).center();
   }

   static boolean admitted(ServerPlayer player, Entity boss) {
      FightVisibility.MemberFields member = FightVisibility.member(player);
      if (member.blockclover$admittedBoss() == boss) {
         return true;
      } else {
         Set<Entity> overlapping = member.blockclover$overlappingBosses();
         return overlapping != null && overlapping.contains(boss);
      }
   }

   static void update(ServerPlayer p) {
      update(p, false);
   }

   private static void update(ServerPlayer p, boolean membershipChanged) {
      FightArenas.Arena previous = NEARBY.get(p);
      Set<Entity> indexed = BOSSES.get(p.getUUID());
      if (indexed != null && indexed.removeIf(Entity::isRemoved) && indexed.isEmpty()) {
         BOSSES.remove(p.getUUID());
      }

      Set<Entity> candidates = indexed != null && !indexed.isEmpty() ? indexed : null;
      Set<Entity> inside = ADMITTED.get(p);
      FightArenas.Arena closest = null;
      Entity primary = null;
      double best = 2304.0;
      double nearestInside = Double.POSITIVE_INFINITY;
      boolean changed = membershipChanged;
      if (candidates != null && p.isAlive() && !p.isSpectator()) {
         if (inside != null) {
            changed = membershipChanged | inside.removeIf(b -> !candidates.contains(b) || b.isRemoved() || !b.isAlive() || b.level() != p.level());
         }

         for (Entity boss : candidates) {
            if (boss.level() == p.level() && !boss.isRemoved() && boss.isAlive()) {
               Vec3 c = FightVisibility.claim(boss).center();
               if (c != null) {
                  double dx = p.getX() - c.x;
                  double dy = p.getY() - c.y;
                  double dz = p.getZ() - c.z;
                  double distance = dx * dx + dz * dz;
                  boolean was = inside != null && inside.contains(boss);
                  boolean entered = ArenaRules.inside(dx, dy, dz, was, !p.onGround());
                  if (entered && !was) {
                     if (inside == null) {
                        inside = new LinkedHashSet<>();
                        ADMITTED.put(p, inside);
                     }

                     inside.add(boss);
                     changed = true;
                  } else if (!entered && was) {
                     inside.remove(boss);
                     changed = true;
                  }

                  if (entered && distance < nearestInside) {
                     primary = boss;
                     nearestInside = distance;
                  }

                  if ((entered || !(Math.abs(dy) > 20.0)) && !(distance > best)) {
                     closest = previous != null && previous.boss == boss && previous.admitted == entered ? previous : new FightArenas.Arena(boss, c, entered);
                     best = distance;
                  }
               }
            }
         }
      } else if (inside != null) {
         inside.clear();
         changed = true;
      }

      if (inside != null && inside.isEmpty()) {
         ADMITTED.remove(p);
      }

      if (previous != closest || changed || FightVisibility.member(p).blockclover$admittedBoss() != primary) {
         if (closest == null) {
            NEARBY.remove(p);
         } else {
            NEARBY.put(p, closest);
         }

         if (changed || FightVisibility.member(p).blockclover$admittedBoss() != primary) {
            FightVisibility.Audience audience = primary == null ? null : FightVisibility.claim(primary).audience();
            if (inside != null && inside.size() > 1) {
               HashSet<UUID> union = new HashSet<>();

               for (Entity bossx : inside) {
                  union.addAll(FightVisibility.claim(bossx).members());
               }

               audience = new FightVisibility.Audience(union);
            }

            FightVisibility.member(p).blockclover$setAdmission(primary, audience, inside != null && inside.size() > 1 ? Set.copyOf(inside) : null);
         }

         if (changed) {
            FightTracking.refresh(p);
         }

         if (previous != closest) {
            Vec3 center = closest == null ? null : closest.center;
            boolean admitted = closest != null && closest.admitted;
            SoftWalls.arena(p, center, 24.0, admitted);
            FightTracking.arena(p, center, 24.0F, admitted);
         }
      }
   }

   private static void clear(ServerPlayer p) {
      NEARBY.remove(p);
      SoftWalls.arena(p, null, 0.0, false);
      FightVisibility.member(p).blockclover$setAdmission(null, null, null);
      ADMITTED.remove(p);
   }

   private record Arena(Entity boss, Vec3 center, boolean admitted) {
   }
}
