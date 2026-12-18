package com.blockclover.client.qa.scenario;

import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatRules;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.MoveHits;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import org.jspecify.annotations.Nullable;

final class VaultWardenProbe {
   static final String LANCES = "warden_ink_lances";
   static final String BRANDS = "warden_seal_brands";
   private static boolean installed;
   @Nullable
   private static volatile VaultWardenProbe current;
   private final List<VaultWardenProbe.Mark> marks = new ArrayList<>();
   private final List<Long> damageTicks = new ArrayList<>();
   private final UUID bossId;
   private final UUID playerId;
   private final String move;
   private final AABB original;
   private final float health;
   @Nullable
   private CloverCastService.Running cast;
   private boolean finished;
   private final Consumer<Post> hurt = this::damage;

   VaultWardenProbe(Mob boss, ServerPlayer player, String move) {
      install();
      stop();
      this.bossId = boss.getUUID();
      this.playerId = player.getUUID();
      this.move = move;
      this.original = player.getBoundingBox();
      this.health = player.getHealth();
      NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
      current = this;
   }

   private static void install() {
      if (!installed) {
         installed = true;
         Tells.observe((caster, shape, tick, duration, id) -> {
            VaultWardenProbe v = current;
            if (v != null && v.bossId.equals(caster.getUUID()) && v.move.equals(id)) {
               if (v.cast == null) {
                  v.cast = CloverCastService.casting(caster);
               }

               v.marks.add(new VaultWardenProbe.Mark(shape, tick, duration));
            }
         });
         MoveHits.observeFlightEnd((caster, id, start, hit) -> {
            VaultWardenProbe v = current;
            if (v != null && v.bossId.equals(caster.getUUID()) && v.move.equals(id) && v.cast != null && v.cast.startTick() == start) {
               v.finished = true;
            }
         });
      }
   }

   private void damage(Post e) {
      if (this.cast != null
         && this.playerId.equals(e.getEntity().getUUID())
         && this.move.equals(Combat.resolvingMove())
         && e.getSource().getEntity() != null
         && this.bossId.equals(e.getSource().getEntity().getUUID())) {
         this.damageTicks.add(e.getEntity().level().getGameTime() - this.cast.startTick());
      }
   }

   static void stop() {
      VaultWardenProbe v = current;
      current = null;
      if (v != null) {
         NeoForge.EVENT_BUS.unregister(v.hurt);
      }
   }

   boolean warned(int count) {
      return this.marks.size() >= count;
   }

   boolean finished() {
      return this.finished;
   }

   String observations(ServerPlayer player) {
      long base = this.cast == null ? 0L : this.cast.startTick();
      return String.format(
         Locale.ROOT,
         "%s marks=%s damageTicks=%s hp=%.2f->%.2f lateral=%.2f finished=%s",
         this.move,
         this.marks.stream().map(m -> m.start - base + "+" + m.ticks + " " + m.shape).toList(),
         this.damageTicks,
         this.health,
         player.getHealth(),
         player.getX() - this.original.getCenter().x,
         this.finished
      );
   }

   @Nullable
   String check(ServerPlayer player, boolean dodge) {
      if (this.finished && this.cast != null && this.move.equals(this.cast.moveId())) {
         List<CombatTable.ShapeRow> rows = CombatTable.get().moves().get(this.move);
         if (this.marks.size() == 3 && rows.size() == 3) {
            if (!this.marks.getFirst().shape.hits(this.original)) {
               return "first warning missed stationary body";
            } else {
               Map<String, Double> beats = Map.of(
                  "travel", (double)(this.cast.launchTick() - this.cast.startTick()), "impact", (double)(this.cast.impactTick() - this.cast.startTick())
               );

               for (int i = 0; i < 3; i++) {
                  VaultWardenProbe.Mark mark = this.marks.get(i);
                  if (i > 0 && mark.start <= this.marks.get(i - 1).start) {
                     return "overlapping mark starts";
                  }

                  CombatTable.ShapeRow row = rows.get(i);
                  long impact = Math.round(CombatRules.time(row.from(), beats));
                  if (mark.ticks < 10 || mark.start + mark.ticks != this.cast.startTick() + impact || Math.abs(mark.shape.radius() - row.radius()) > 0.001) {
                     return "short or mismatched warning " + i;
                  }

                  if (this.move.equals("warden_seal_brands")) {
                     if (mark.shape.kind() != TellShape.Kind.CIRCLE) {
                        return "expected circle";
                     }

                     for (int j = 0; j < i; j++) {
                        if (mark.shape.origin().distanceTo(this.marks.get(j).shape.origin()) < 1.0) {
                           return "stacked brand circles";
                        }
                     }
                  } else {
                     double near = row.params().has("near") ? row.params().get("near").getAsDouble() : 0.0;
                     if (mark.shape.kind() != TellShape.Kind.LINE
                        || Math.abs(mark.shape.length() + near - row.params().get("length").getAsDouble()) > 0.001
                        || Math.abs(mark.shape.yaw() - this.marks.getFirst().shape.yaw() - row.params().get("turn").getAsDouble()) > 0.001) {
                        return "lance shape " + i;
                     }
                  }
               }

               if (dodge) {
                  if (Math.abs(player.getX() - this.original.getCenter().x) < 2.0 || !this.damageTicks.isEmpty() || player.getHealth() < this.health) {
                     return "side step failed";
                  }
               } else if (this.damageTicks.isEmpty()
                  || player.getHealth() >= this.health
                  || this.damageTicks.getFirst() != this.marks.getFirst().start + this.marks.getFirst().ticks - this.cast.startTick()) {
                  return "first hit and first warning disagree";
               }

               return null;
            }
         } else {
            return "expected three warnings and three strikes";
         }
      } else {
         return "cast did not complete";
      }
   }

   private record Mark(TellShape shape, long start, int ticks) {
   }
}
