package com.blockclover.relic.spell;

import com.blockclover.combat.Binds;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class DesertCoffinSpell implements RelicSpell {
   private static final Map<UUID, DesertCoffinSpell.State> CASTS = new HashMap<>();
   private static final Map<UUID, DesertCoffinSpell.RootHold> ROOTED = new HashMap<>();
   private static final Map<UUID, Vec3> QA_LAST_CENTRE = new HashMap<>();
   private static final Set<UUID> QA_RESISTED = new HashSet<>();

   public DesertCoffinSpell() {
      ScrollTrioRuntime.attach(this);
   }

   @Override
   public String moveId() {
      return "scroll_desert_coffin";
   }

   @Override
   public void onRegister() {
      ScrollTrioRuntime.register();
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         ScrollTrioRuntime.register();
         Vec3 aim = cast.aimAtLock() != null ? cast.aimAtLock() : ScrollServer.aim(cast, 16.0);
         Vec3 centre = ScrollServer.onGround(level, caster, ScrollAreaRules.spot(caster.position(), aim, 16.0, caster.getYRot()));
         DesertCoffinSpell.State s = new DesertCoffinSpell.State(level, caster, level.getGameTime(), centre);
         CASTS.put(caster.getUUID(), s);
         QA_LAST_CENTRE.put(caster.getUUID(), centre);
         Tells.show(caster, TellShape.circle(centre, 3.0), 16, "scroll_desert_coffin");
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      DesertCoffinSpell.State s = CASTS.get(caster.getUUID());
      if (s != null) {
         if (caster.level() instanceof ServerLevel level && level == s.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())) {
            int t = (int)(level.getGameTime() - s.release);
            if (DesertCoffinRules.closes(t)) {
               CASTS.remove(caster.getUUID(), s);
               long now = level.getGameTime();

               for (LivingEntity e : ScrollServer.near(caster, s.centre, 3.5, 1.5, 1.5)) {
                  if (DesertCoffinRules.caught(s.centre, ScrollServer.body(caster, e))
                     && ScrollServer.hit(caster, e, "scroll_desert_coffin", 8.0F, s.centre, true)
                     && e.isAlive()) {
                     int root = DesertCoffinRules.rootTicks(
                        ScrollTrioRuntime.isBoss(e),
                        ScrollTrioRuntime.isArmoured(e),
                        Binds.isBound(e) || TomePowersServer.isBoundByTome(e.getUUID()),
                        Binds.isBindImmune(e)
                     );
                     if (root > 0 && Binds.bind(e, s.centre, 3.0, root, false)) {
                        QA_RESISTED.remove(e.getUUID());
                        ROOTED.put(e.getUUID(), new DesertCoffinSpell.RootHold(caster.getUUID(), level, e.getUUID(), now + root));
                     } else {
                        QA_RESISTED.add(e.getUUID());
                        ScrollTrioRuntime.particles(level, ParticleTypes.ENCHANTED_HIT, e.position().add(0.0, 1.0, 0.0), 8, 0.35, 0.35, 0.35, 0.05);
                     }
                  }
               }
            }
         } else {
            CASTS.remove(caster.getUUID(), s);
            Tells.drop(caster);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      DesertCoffinSpell.State s = CASTS.remove(id);
      if (s != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }

      if (reason == EndReason.CASTER_GONE) {
         releaseRootsByCaster(id);
      }
   }

   void pruneExpiredRoots(MinecraftServer server) {
      if (!ROOTED.isEmpty()) {
         Iterator<DesertCoffinSpell.RootHold> it = ROOTED.values().iterator();

         while (it.hasNext()) {
            DesertCoffinSpell.RootHold h = it.next();
            long now = h.level.getGameTime();
            if (!(now < h.until && h.level.getEntity(h.victimId) instanceof LivingEntity le) || !le.isAlive() || !Binds.isBound(le)) {
               it.remove();
            }
         }
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         DesertCoffinSpell.State s = CASTS.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }

      Iterator<Entry<UUID, DesertCoffinSpell.RootHold>> it = ROOTED.entrySet().iterator();

      while (it.hasNext()) {
         DesertCoffinSpell.RootHold h = it.next().getValue();
         if (drop.contains(h.casterId) || drop.contains(h.victimId)) {
            if (h.level.getEntity(h.victimId) instanceof LivingEntity le && le.isAlive()) {
               Binds.free(le);
            }

            it.remove();
         }
      }
   }

   void clearAll() {
      for (DesertCoffinSpell.RootHold h : ROOTED.values()) {
         if (h.level.getEntity(h.victimId) instanceof LivingEntity le && le.isAlive()) {
            Binds.free(le);
         }
      }

      CASTS.clear();
      ROOTED.clear();
      QA_LAST_CENTRE.clear();
      QA_RESISTED.clear();
   }

   private static void releaseRootsByCaster(UUID casterId) {
      Iterator<DesertCoffinSpell.RootHold> it = ROOTED.values().iterator();

      while (it.hasNext()) {
         DesertCoffinSpell.RootHold h = it.next();
         if (h.casterId.equals(casterId)) {
            if (h.level.getEntity(h.victimId) instanceof LivingEntity le && le.isAlive()) {
               Binds.free(le);
            }

            it.remove();
         }
      }
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId);
   }

   public static int qaRootedCount(UUID casterId) {
      int n = 0;

      for (DesertCoffinSpell.RootHold h : ROOTED.values()) {
         if (h.casterId.equals(casterId)) {
            n++;
         }
      }

      return n;
   }

   @Nullable
   public static Vec3 qaLastCentre(UUID casterId) {
      return QA_LAST_CENTRE.get(casterId);
   }

   public static boolean qaResisted(UUID victimId) {
      return QA_RESISTED.contains(victimId);
   }

   private record RootHold(UUID casterId, ServerLevel level, UUID victimId, long until) {
   }

   private record State(ServerLevel level, LivingEntity caster, long release, Vec3 centre) {
   }
}
