package com.blockclover.client.magic.vfx;

import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CloverSpellReturnPayload;
import com.blockclover.network.SpellContactPayload;
import com.google.gson.JsonArray;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverReturnedSpellEffects {
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private static final String[] FLAME_KNOTS = new String[]{"c4", "c5", "c6", "c7", "c8", "c9", "c10"};
   private static final Map<ClashContacts.Key, CloverReturnedSpellEffects.Flight> LIVE = new LinkedHashMap<>();
   private static final Set<ClashContacts.Key> FINISHED = new LinkedHashSet<>();
   private static final Map<String, CloverMagnaEffectLayers> MODELS = new HashMap<>();
   @Nullable
   private static CloverSpellReturnPayload launch;
   @Nullable
   private static CloverSpellReturnPayload lastStop;

   private CloverReturnedSpellEffects() {
   }

   @Nullable
   public static CloverSpellReturnPayload lastLaunch() {
      return launch;
   }

   @Nullable
   public static CloverSpellReturnPayload lastEnd() {
      return lastStop;
   }

   static boolean active() {
      return !LIVE.isEmpty();
   }

   static void accept(CloverSpellReturnPayload p) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && !FINISHED.contains(p.incoming())) {
         long now = level.getGameTime();
         ClashContacts.Key blade = new ClashContacts.Key(p.wielder(), "", p.startTick(), 0);
         if (p.outcome() == CloverSpellReturnPayload.Outcome.LAUNCH) {
            if (LIVE.containsKey(p.incoming()) || now - p.startTick() > 180L) {
               return;
            }

            launch = p;
            LIVE.put(p.incoming(), new CloverReturnedSpellEffects.Flight(p));
            CloverClashEffects.accept(new SpellContactPayload(SpellContactPayload.Kind.DEFLECT, p.incoming(), blade, p.position(), p.startTick(), 0.0F));
         } else {
            lastStop = p;
            LIVE.remove(p.incoming());
            FINISHED.add(p.incoming());
            if (FINISHED.size() > 96) {
               FINISHED.remove(FINISHED.iterator().next());
            }

            if (p.outcome() != CloverSpellReturnPayload.Outcome.MISS) {
               CloverClashEffects.accept(new SpellContactPayload(SpellContactPayload.Kind.RETURN_HIT, p.incoming(), blade, p.position(), now, 0.0F));
            }
         }
      }
   }

   static void draw(long tick, double partial, CloverMagnaEffects.Draw batch) {
      LIVE.values().removeIf(f -> {
         double age = Math.max(0.0, tick - f.p.startTick() + partial);
         double distance = age * f.speed;
         if (!(age > 180.0) && !(distance > f.p.range())) {
            Vec3 pos = f.p.position().add(f.forward.scale(distance));
            f.clipTrail(distance);
            CloverVfxMove art = CloverMoveVfxRenderer.move(f.art);
            if (art != null) {
               batch.draw(new CloverActiveCasts.Cast(-1, art, f, f.p.startTick(), pos.x, pos.y, pos.z, 180.0F), age);
            }

            return false;
         } else {
            return true;
         }
      });
   }

   private static double[] xyz(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   @Nullable
   private static CloverMagnaEffectLayers models(String move) {
      CloverMoveDef def = CloverMoveVfxRenderer.def(move);
      if (def == null) {
         return null;
      } else {
         String ids = switch (move) {
            case "hage_three_leaf_mana_bolt" -> "ball|braid";
            case "magna_exploding_fireball" -> "comet";
            case "magna_grand_slam" -> "drive";
            case "magna_exploding_buckshot" -> "shot_1";
            case "noelle_sea_dragons_waterball" -> "core|rim|film";
            case "heath_ice_funeral" -> "return_shard_1";
            case "heath_cage_of_infinite_hail" -> "hail_1";
            case "luck_thunderclap_crumbling_orb" -> "orb_1|lash_1";
            case "mars_harpe" -> "blade_1";
            case "yuno_wind_blades_shower" -> "knife_1";
            case "yuno_swift_white_hawk" -> "hawk|eyes";
            case "sekke_magnum_cannonball" -> "sekcbshot_ball_1";
            case "sekke_mana_whip" -> "head";
            case "mage_ember_bolt" -> "dart";
            default -> (String)def.layers()
               .stream()
               .filter(l -> "model".equals(l.kind()) && "path".equals(l.orient()) && !l.id().startsWith("tell"))
               .map(CloverMoveDef.Layer::id)
               .findFirst()
               .orElse("");
         };
         return CloverMagnaEffectLayers.make(def, id -> id.matches(ids), (layer, id) -> {
            double start = layer.get("start").getAsDouble();
            CloverMagnaEffectLayers.retime(layer, t -> t - start);
            layer.addProperty("start", 0);
            layer.addProperty("end", 181);
            layer.addProperty("anchor", "chest");
            layer.addProperty("orient", "frame");
            layer.addProperty("scale", 1);
            layer.addProperty("dissolve", 0);
            layer.remove("scalePath");
            JsonArray offset = new JsonArray();
            offset.add(0);
            offset.add(0);
            offset.add(0);
            layer.add("offset", offset);
            if ("hage_three_leaf_mana_bolt".equals(move) && id.equals("ball")) {
               layer.addProperty("clipStart", -4);
            }
         });
      }
   }

   static void clear() {
      LIVE.clear();
      FINISHED.clear();
      MODELS.clear();
      lastStop = null;
      launch = null;
   }

   private static final class Flight implements CloverVfxSource, CloverVfxLook, CloverMoveCore.Env {
      final CloverSpellReturnPayload p;
      final Vec3 forward;
      final double speed;
      final double size;
      final String art;
      @Nullable
      final CloverMagnaEffectLayers layers;
      final CloverMoveCore.Frame frame;
      final float[] plane = new float[8];
      double knotSpacing = 1.0;

      Flight(CloverSpellReturnPayload packet) {
         this.p = packet;
         this.forward = this.p.velocity().normalize();
         this.speed = this.p.velocity().length();
         String move = this.p.incoming().move();
         CloverMagnaEffectLayers model = CloverReturnedSpellEffects.MODELS.computeIfAbsent(move, CloverReturnedSpellEffects::models);
         if (model == null || model.slots().length == 0) {
            move = "hage_three_leaf_mana_bolt";
            model = CloverReturnedSpellEffects.MODELS.computeIfAbsent(move, CloverReturnedSpellEffects::models);
         }

         this.art = move;
         this.layers = model;
         String yaw = this.art;

         this.size = switch (yaw) {
            case "magna_exploding_fireball" -> this.p.radius() / 0.7;
            case "magna_exploding_buckshot" -> this.p.radius() / 0.41;
            default -> 1.0;
         };
         double yaw = Math.atan2(-this.forward.x, -this.forward.z);
         Vec3 right = new Vec3(Math.cos(yaw), 0.0, -Math.sin(yaw));
         this.frame = new CloverMoveCore.Frame(
            new double[3],
            CloverReturnedSpellEffects.xyz(right),
            CloverReturnedSpellEffects.xyz(right.cross(this.forward)),
            CloverReturnedSpellEffects.xyz(this.forward)
         );
      }

      void clipTrail(double distance) {
         if (this.art.equals("magna_exploding_fireball")) {
            double tail = 2.85 * this.size;
            this.knotSpacing = Math.min(1.0, Math.min(distance, 4.0 * this.speed) / tail);
            this.plane[0] = (float)this.forward.x;
            this.plane[1] = (float)this.forward.y;
            this.plane[2] = (float)this.forward.z;
            this.plane[3] = (float)(0.035 - this.forward.dot(this.p.position()));
            this.plane[7] = -1.0F;
         }
      }

      @Override
      public void evaluate(double age, CloverVfxSource.Sink sink) {
         if (this.layers != null) {
            if (this.knotSpacing >= 1.0) {
               this.layers.draw(age, this, sink);
            } else {
               BiConsumer<CloverVfxModels.Model, double[]> previous = CloverVfxModels.poseHook;
               CloverVfxModels.poseHook = this::spaceTail;

               try {
                  this.layers.draw(age, this, sink);
               } finally {
                  CloverVfxModels.poseHook = previous;
               }
            }
         }
      }

      private void spaceTail(CloverVfxModels.Model model, double[] pose) {
         for (String bone : CloverReturnedSpellEffects.FLAME_KNOTS) {
            model.spaceBoneZ(bone, pose, this.knotSpacing);
         }
      }

      @Nullable
      @Override
      public float[] cut() {
         return this.art.equals("magna_exploding_fireball") ? this.plane : null;
      }

      @Override
      public boolean inAir() {
         return true;
      }

      @Override
      public double modelScale(CloverMoveDef.Layer l, double t) {
         return this.size;
      }

      @Override
      public CloverMoveCore.Frame frame(String anchor, double tick) {
         return this.frame;
      }

      @Override
      public long castSeed() {
         return this.p.startTick();
      }

      @Override
      public double[][] bookRim(double tick) {
         return new double[0][];
      }
   }
}
