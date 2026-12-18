package com.blockclover.client.magic.vfx;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.PhaseArenaRules;
import com.blockclover.magic.CloverMoveSpace;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

public final class CloverPhaseArenas {
   private static final Set<Integer> WATCHED = new HashSet<>();
   private static final Map<Integer, CloverPhaseArenas.View> VIEWS = new HashMap<>();

   private CloverPhaseArenas() {
   }

   public static void register() {
      FighterPhase.onArrival(entity -> WATCHED.add(entity.getId()));
      NeoForge.EVENT_BUS.addListener(event -> tick(Minecraft.getInstance().level));
      NeoForge.EVENT_BUS.addListener(event -> clear());
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   private static void clear() {
      WATCHED.clear();
      VIEWS.clear();
   }

   static boolean active() {
      return !VIEWS.isEmpty();
   }

   public static void conceal(int fighter) {
      WATCHED.remove(fighter);
      VIEWS.remove(fighter);
   }

   public static int submittedSwords(int fighter) {
      CloverPhaseArenas.View view = VIEWS.get(fighter);
      return view == null ? 0 : view.submitted;
   }

   public static double dimWeight(int fighter) {
      CloverPhaseArenas.View view = VIEWS.get(fighter);
      return view == null ? 0.0 : view.dimWeight;
   }

   private static void tick(@Nullable ClientLevel level) {
      if (level != null && (!WATCHED.isEmpty() || !VIEWS.isEmpty())) {
         long now = level.getGameTime();
         WATCHED.removeIf(id -> {
            if (level.getEntity(id) instanceof LivingEntity fighter && !ClientFightGroups.hasGhost(id)) {
               FighterPhase phase = FighterPhase.of(fighter);
               CloverPhaseArenas.View view = VIEWS.get(id);
               if (phase != null && phase.arena() != null) {
                  if (view == null || !Double.isNaN(view.gone) || !view.arena.equals(phase.arena())) {
                     VIEWS.put(id, new CloverPhaseArenas.View(phase.arena()));
                  }
               } else if (view != null && Double.isNaN(view.gone)) {
                  view.gone = now;
               }

               return phase == null;
            } else {
               VIEWS.remove(id);
               return true;
            }
         });
         VIEWS.entrySet().removeIf(e -> ClientFightGroups.hasGhost(e.getKey()) || now - e.getValue().gone >= 20.0);
      }
   }

   static void draw(double now, Vector3dc camera, Consumer<CloverActiveCasts.Cast> drawer, CloverPhaseArenas.Dims dims) {
      for (CloverPhaseArenas.View view : VIEWS.values()) {
         FighterPhase.Arena a = view.arena;
         view.submitted = 0;
         view.dimWeight = 0.0;
         double age = now - a.from();
         double gone = now - view.gone;
         double reach = a.radius() + 6.0;
         if (!(age < 0.0)) {
            double dim = PhaseArenaRules.dim(a.dim(), 20.0, gone);
            double weight = CloverScreenFlash.screenWeight(dim, a.radius(), reach, camera.distance(a.at().x, a.at().y, a.at().z), 1.0);
            view.dimWeight = weight;
            if (weight > 0.0) {
               dims.dim(weight, dim, a.radius(), reach, a.at().x, a.at().y, a.at().z, a.sword());
            }

            CloverVfxMove move = CloverMoveVfxRenderer.move(a.sword());
            if (move != null) {
               view.sampleGround((long)now);

               for (int layer = 0; layer < move.layers().size(); layer++) {
                  if ("arena_swords_0".equals(move.layers().get(layer).id())) {
                     double dissolve = Double.isNaN(gone) ? 0.0 : Math.clamp(gone / 20.0, 0.0, 1.0);
                     CloverPhaseArenas.Sword planted = new CloverPhaseArenas.Sword(layer, age, dissolve);

                     for (int k = 0; k < view.posts.length; k++) {
                        if (PhaseArenaRules.stands(view.floors[k], a.at().y)) {
                           double[] post = view.posts[k];
                           drawer.accept(new CloverActiveCasts.Cast(-1, move, planted, a.from(), post[0], view.floors[k], post[2], a.yaw()));
                           view.submitted++;
                        }
                     }
                     break;
                  }
               }
            }
         }
      }
   }

   @FunctionalInterface
   interface Dims {
      void dim(double var1, double var3, double var5, double var7, double var9, double var11, double var13, String var15);
   }

   private record Sword(int layer, double age, double dissolve) implements CloverVfxSource {
      @Override
      public void evaluate(double tick, CloverVfxSource.Sink sink) {
         sink.model(
            this.layer,
            0.0,
            -0.6,
            0.0,
            0.0,
            0.0,
            0.0,
            true,
            -180.0,
            -90.0,
            0.0,
            1.0,
            "still",
            2.0 + this.age / 20.0,
            (int)(this.age / 2.0) % 4,
            "light",
            "light",
            0.0,
            0,
            this.dissolve
         );
      }
   }

   private static final class View {
      final FighterPhase.Arena arena;
      final double[][] posts;
      final double[] floors;
      long sampledAt = Long.MIN_VALUE;
      int submitted;
      double dimWeight;
      double gone = Double.NaN;

      View(FighterPhase.Arena arena) {
         this.arena = arena;
         CloverMoveSpace ring = new CloverMoveSpace(arena.at().x, arena.at().y, arena.at().z, arena.yaw());
         this.posts = new double[arena.swords()][];
         this.floors = new double[this.posts.length];

         for (int k = 0; k < this.posts.length; k++) {
            this.posts[k] = ring.toWorld(PhaseArenaRules.post(k, this.posts.length, arena.radius()));
         }
      }

      void sampleGround(long tick) {
         if (this.sampledAt == Long.MIN_VALUE || tick - this.sampledAt >= 10L) {
            for (int k = 0; k < this.posts.length; k++) {
               this.floors[k] = CloverMoveVfxRenderer.terrainAt(this.posts[k][0], this.posts[k][2], this.arena.at().y);
            }

            this.sampledAt = tick;
         }
      }
   }
}
