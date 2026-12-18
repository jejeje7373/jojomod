package com.blockclover.combat;

import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.motion.RevchiEncounterChains;
import com.blockclover.network.CastStartPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RevchiChainSweep<T> {
   private final String move;
   private final boolean binding;
   private RevchiChainPath[] paths = new RevchiChainPath[0];
   @Nullable
   private AABB bounds;
   private int spent;

   public RevchiChainSweep(String move) {
      this.move = move;
      this.binding = "revchi_iron_chain_binding".equals(move);
   }

   public void lock(CastStartPayload payload) {
      this.paths = RevchiChainPath.of(payload);
      this.bounds = null;

      for (RevchiChainPath path : this.paths) {
         this.bounds = this.bounds == null ? path.bounds : this.bounds.minmax(path.bounds);
      }
   }

   @Nullable
   public AABB bounds() {
      return this.bounds;
   }

   public int spent() {
      return this.spent;
   }

   public void spend(int mask) {
      this.spent |= mask;
   }

   public boolean active(int age) {
      int start = this.binding ? CloverRevchiKit.binding().encounterCommit() : CloverRevchiKit.page(this.move).commit();
      return this.bounds != null
         && age >= start
         && age <= (this.binding ? RevchiEncounterChains.rakeEnd(this.move, 2) : CloverRevchiKit.viper().finalAt())
         && this.spent != (this.binding ? 1 : 31);
   }

   public static boolean inParty(UUID owner, UUID id, boolean player, @Nullable UUID fighterOwner, String kit) {
      return player ? owner.equals(id) : owner.equals(fighterOwner) && ("asta_ally".equals(kit) || "yuno_ally".equals(kit));
   }

   public List<RevchiChainSweep.Contact<T>> contacts(int age, List<RevchiChainSweep.Body<T>> bodies, @Nullable T preferred, RevchiChainSweep.Wall wall) {
      return this.contacts(age, bodies, preferred, wall, (a, b) -> true);
   }

   public List<RevchiChainSweep.Contact<T>> contacts(
      int age, List<RevchiChainSweep.Body<T>> bodies, @Nullable T preferred, RevchiChainSweep.Wall wall, BiPredicate<Vec3, Vec3> clear
   ) {
      if (this.active(age) && !bodies.isEmpty()) {
         List<RevchiChainSweep.Contact<T>> hits = new ArrayList<>();

         for (int i = 0; i < this.paths.length; i++) {
            int bit = this.binding ? 1 : 1 << i;
            double from = Math.max((double)(age - 1), RevchiEncounterChains.launch(this.move, i));
            double to = Math.min((double)age, RevchiEncounterChains.rakeEnd(this.move, i));
            boolean cut = !this.binding && age >= RevchiEncounterChains.returnStart(i);
            if (cut) {
               bit = 16;
               from = Math.max((double)(age - 1), RevchiEncounterChains.returnStart(i));
               to = Math.min(age, CloverRevchiKit.viper().finalAt());
            }

            if (!(from > to) && (this.spent & bit) == 0) {
               RevchiChainPath path = this.paths[i];
               double obstruction = wall.obstruction(path, to);

               for (RevchiChainSweep.Body<T> body : bodies) {
                  if (path.bounds.intersects(body.reach())) {
                     double hit = path.contact(from, to, age, cut, obstruction, body.previous(), body.movement(), clear);
                     if (Double.isFinite(hit)) {
                        hits.add(new RevchiChainSweep.Contact<>(bit, i, hit, body.victim(), body.order()));
                     }
                  }
               }
            }
         }

         hits.sort(
            Comparator.comparingDouble(RevchiChainSweep.Contact::age)
               .thenComparingInt(h -> h.victim() == preferred ? 0 : 1)
               .thenComparingInt(RevchiChainSweep.Contact::order)
         );
         return hits;
      } else {
         return List.of();
      }
   }

   public boolean consume(RevchiChainSweep.Contact<T> hit) {
      if ((this.spent & hit.bit()) != 0) {
         return false;
      } else {
         this.spend(hit.bit());
         return true;
      }
   }

   public record Body<T>(T victim, int order, Vec3 movement, AABB previous, AABB reach) {
      public static <T> RevchiChainSweep.Body<T> moved(T victim, int order, AABB current, Vec3 delta) {
         AABB old = current.move(delta.reverse());
         return new RevchiChainSweep.Body<>(victim, order, delta, old, old.minmax(current));
      }
   }

   public record Contact<T>(int bit, int strand, double age, T victim, int order) {
   }

   @FunctionalInterface
   public interface Wall {
      double obstruction(RevchiChainPath var1, double var2);
   }
}
