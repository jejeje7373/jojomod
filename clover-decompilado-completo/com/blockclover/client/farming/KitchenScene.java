package com.blockclover.client.farming;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.farming.kitchen.KitchenView;
import com.blockclover.network.KitchenCookPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class KitchenScene {
   private static final float TAU = (float) (Math.PI * 2);
   private static final float HALF = (float) (Math.PI / 2);
   private static final float PX = 0.0625F;
   private static final Map<String, String> WHOLE = Map.of("icon_tato", "tato_whole", "icon_carrot", "carrot_whole", "icon_moguro", "moguro_sprig");
   private static final Map<String, Vec3> SPOT = Map.of(
      "ing0",
      new Vec3(71.25, 73.96875, 47.59375),
      "ing1",
      new Vec3(71.5, 73.96875, 47.59375),
      "ing2",
      new Vec3(71.75, 73.96875, 47.59375),
      "jug",
      new Vec3(72.125, 73.953125, 47.25),
      "mortar",
      new Vec3(72.625, 73.953125, 47.5625),
      "board",
      new Vec3(73.40625, 73.96875, 47.53125),
      "vessel",
      new Vec3(74.5, 74.0, 47.5),
      "serve",
      new Vec3(75.5625, 73.953125, 47.5625)
   );
   private static final float POT_FLOOR = 0.325F;
   private static final float POT_DEPTH = 0.08125F;
   private static final float MORTAR_FLOOR = 0.2F;
   private static final float MORTAR_DEPTH = 0.08125F;
   private static final float PAN_FLOOR = 0.0625F;
   private static final float LIP = 0.25F;
   private final FieldChoreScene s;
   private final double tick;
   private final float t;
   private final boolean still;
   @Nullable
   private final KitchenCookPayload cook;
   private final Map<String, KitchenScene.Glow> lights = new HashMap<>();

   private KitchenScene(FieldChoreScene scene, double tick, @Nullable KitchenCookPayload cook) {
      this.s = scene;
      this.tick = tick;
      this.cook = cook;
      this.t = (float)(tick / 20.0 % 4096.0);
      this.still = (Double)this.s.mc.options.screenEffectScale().get() <= 0.0;
   }

   static void draw(FieldChoreScene scene, @Nullable KitchenView view, double tick, @Nullable KitchenCookPayload cook) {
      KitchenScene kitchen = new KitchenScene(scene, tick, view == null ? null : cook);
      if (view == null) {
         kitchen.resting();
      } else {
         kitchen.cooking(view);
      }

      for (KitchenCookPayload other : KitchenCooks.all().values()) {
         if (other != cook) {
            Entity actor = scene.mc.level.getEntity(other.entityId());
            KitchenView theirs = KitchenView.of(KitchenPlan.plans().get(other.recipe()), other, tick);
            if (actor != null && theirs != null && !theirs.carried().isEmpty()) {
               kitchen.carry(theirs, kitchen.hand(actor));
            }
         }
      }
   }

   private static float clamp(double v) {
      return (float)Math.clamp(v, 0.0, 1.0);
   }

   private static float smooth(double v) {
      float k = clamp(v);
      return k * k * (3.0F - 2.0F * k);
   }

   private static float sin(double v) {
      return (float)Math.sin(v);
   }

   private static float curve(float level) {
      return level / (4.0F - 3.0F * level);
   }

   private static float texel(float v) {
      return Math.round(v * 16.0F) / 16.0F;
   }

   private Vector3f colourAt(Vec3 p) {
      BlockPos pos = BlockPos.containing(p.x, p.y + 0.2, p.z);
      float block = this.s.mc.level.getBrightness(LightLayer.BLOCK, pos) / 15.0F;
      float sky = this.s.mc.level.getBrightness(LightLayer.SKY, pos) / 15.0F;
      EnvironmentAttributeProbe probe = this.s.mc.gameRenderer.mainCamera().attributeProbe();
      Vector3f colour = ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, this.s.partial));
      colour.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.SKY_LIGHT_COLOR, this.s.partial))
            .mul(curve(sky) * (Float)probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, this.s.partial))
      );
      float white = 0.9F * (2.0F * block - 1.0F) * (2.0F * block - 1.0F);
      colour.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.BLOCK_LIGHT_TINT, this.s.partial))
            .lerp(new Vector3f(1.0F), white)
            .mul(curve(block) * 1.4F)
      );
      colour.min(new Vector3f(1.0F)).max(new Vector3f(0.0F));
      float peak = Math.max(colour.x, Math.max(colour.y, colour.z));
      if (peak > 0.0F) {
         float dark = 1.0F - peak;
         float lifted = (1.0F - dark * dark * dark * dark) / peak;
         colour.lerp(new Vector3f(colour).mul(lifted), ((Double)this.s.mc.options.gamma().get()).floatValue());
      }

      return colour;
   }

   private KitchenScene.Glow lightAt(Vec3 p) {
      return new KitchenScene.Glow(this.s.packed(p), 0.0F);
   }

   private KitchenScene.Glow light(String part) {
      return this.lights.computeIfAbsent(part, key -> {
         boolean aimed = this.cook != null && key.equals(KitchenCooks.aimed()) && this.s.mc.player != null && this.cook.entityId() == this.s.mc.player.getId();
         return new KitchenScene.Glow(this.s.packed(SPOT.get(key)), !aimed ? 0.0F : (this.still ? 0.14F : 0.1F + 0.07F * sin(this.t * 6.0F)));
      });
   }

   private Vec3 anchor(String part) {
      Vec3 a = SPOT.get(part);
      double u = (this.tick - KitchenCooks.shakeTick()) / 8.0;
      return !this.still && !(u < 0.0) && !(u >= 1.0) && part.equals(KitchenCooks.shaken())
         ? a.add(Math.sin(u * (float) (Math.PI * 2) * 2.0) * 0.02 * (1.0 - u), 0.0, 0.0)
         : a;
   }

   private void put(String mesh, Matrix4f m, KitchenScene.Glow c) {
      FieldArtwork.lit(WHOLE.getOrDefault(mesh, mesh), m, c.light, 1.0F, 1.0F, 1.0F, c.flash);
   }

   private void put(String mesh, KitchenScene.Pose pose, KitchenScene.Glow c) {
      this.put(mesh, this.s.at(pose.at).rotate(pose.turn), c);
   }

   private static KitchenScene.Pose blend(KitchenScene.Pose from, KitchenScene.Pose to, float k) {
      return new KitchenScene.Pose(from.at.lerp(to.at, k).add(0.0, Math.sin(Math.PI * k) * 0.07, 0.0), new Quaternionf(from.turn).slerp(to.turn, k));
   }

   private void puff(Vec3 p, float size, float r, float g, float b, float alpha, int layer) {
      FieldArtwork.soft("puff", this.s.at(p).rotate(this.s.mc.gameRenderer.mainCamera().rotation()).scale(size), r, g, b, alpha, layer, true);
   }

   private Vec3 hand(Entity actor) {
      if (actor != this.s.mc.getCameraEntity() || this.s.mc.gameRenderer.mainCamera().isDetached() && !CloverTaskCamera.hidesLocalPlayer(actor)) {
         double yaw = Math.toRadians(actor.getViewYRot(this.s.partial));
         double fx = -Math.sin(yaw);
         double fz = Math.cos(yaw);
         return actor.getPosition(this.s.partial).add(fx * 0.44 - fz * 0.26, 0.98, fz * 0.44 + fx * 0.26);
      } else {
         Vector3f offset = this.s.mc.gameRenderer.mainCamera().rotation().transform(new Vector3f(0.3F, -0.3F, -0.62F));
         return this.s.eye.add(offset.x, offset.y, offset.z);
      }
   }

   private void resting() {
      this.put("pot_empty", this.s.at(this.anchor("vessel")), this.light("vessel"));
      this.mortar(this.s.at(this.anchor("mortar")), "empty", 0.0F, this.light("mortar"));
      this.put("pestle", this.pestleRest(), this.light("mortar"));
      this.put("jug", this.jugRest(), this.light("jug"));
      this.put("knife", this.knifeRest(), this.light("board"));
      this.put("spoon", this.spoonRest(), this.light("serve"));
      this.put("ladle", this.ladleRest(), this.light("serve"));
   }

   private KitchenScene.Pose jugRest() {
      return new KitchenScene.Pose(this.anchor("jug"), new Quaternionf());
   }

   private KitchenScene.Pose pestleRest() {
      return new KitchenScene.Pose(this.anchor("mortar").add(0.1875, 0.075, -0.4375), new Quaternionf().rotateZ((float) (Math.PI / 2)));
   }

   private KitchenScene.Pose knifeRest() {
      return new KitchenScene.Pose(
         this.anchor("board").add(0.25, 0.03125, -0.09375), new Quaternionf().rotateX((float) (Math.PI / 2)).rotateY((float) (Math.PI / 2))
      );
   }

   private KitchenScene.Pose spoonRest() {
      return new KitchenScene.Pose(
         this.anchor("serve").add(0.25, 0.03125, -0.4375), new Quaternionf().rotateZ((float) (Math.PI / 2)).rotateY((float) (Math.PI / 2))
      );
   }

   private KitchenScene.Pose ladleRest() {
      return new KitchenScene.Pose(new Vec3(75.84375, 73.3125, 47.96875), new Quaternionf().rotateY((float) (-Math.PI / 2)));
   }

   private void mortar(Matrix4f m, String content, float level, KitchenScene.Glow c) {
      this.put("mortar", new Matrix4f(m), c);
      float surface = 0.2F + 0.08125F * level;
      switch (content) {
         case "wheat":
            this.put("wheat_ears", new Matrix4f(m).translate(0.0F, 0.25F, 0.03125F), c);
            break;
         case "flour":
            this.put("flour", new Matrix4f(m).translate(0.0F, 0.1875F, 0.0F), c);
            break;
         case "dough":
            this.put("dough_ball", new Matrix4f(m).translate(0.0F, 0.1875F, 0.0F), c);
            break;
         case "pulp":
            this.put("pulp", new Matrix4f(m).translate(0.0F, (2.5F + 0.5F * Math.min(1.0F, 2.0F * level)) * 0.0625F, 0.0F), c);
            break;
         case "batter":
            this.put("batter_disc", new Matrix4f(m).translate(0.0F, surface, 0.0F), c);
            break;
         case "juice":
            this.put("juice_disc", new Matrix4f(m).translate(0.0F, surface, 0.0F), c);
      }
   }

   private void cooking(KitchenView v) {
      KitchenPlan plan = this.cook == null ? null : KitchenPlan.plans().get(this.cook.recipe());
      KitchenPlan.KitchenStep now = plan == null ? null : plan.steps().get(this.cook.index());
      KitchenPlan.KitchenStep before = plan != null && this.cook.index() != 0 ? plan.steps().get(this.cook.index() - 1) : null;
      boolean beating = now != null && now.kind() == KitchenPlan.Kind.HIT && this.cook.beats() > 0;
      float arrive = this.cook != null && !beating ? smooth((this.tick - this.cook.changed()) / 7.0) : 1.0F;
      boolean running = this.cook == null || this.cook.hold() >= 0L;
      double worked = this.cook == null ? v.toolPhase() * 40.0F : this.cook.held(this.tick);
      Entity actor = (Entity)(this.cook == null ? this.s.mc.player : this.s.mc.level.getEntity(this.cook.entityId()));
      Vec3 hand = this.hand((Entity)(actor == null ? this.s.mc.player : actor));
      boolean pot = v.vessel().equals("pot");
      boolean skillet = v.vessel().equals("skillet");
      float heat = v.heat();
      float level = 0.325F + 0.08125F * smooth(v.water());
      boolean liquidMortar = v.mortar().equals("batter") || v.mortar().equals("juice");
      float mortarSurface = 0.2F + 0.08125F * v.mortarLevel();
      Vec3 stove = this.anchor("vessel");
      KitchenScene.Glow stoveLight = this.light("vessel");
      float toss = v.pan().equals("flipping") && !this.still ? sin(Math.PI * v.flipPhase()) : 0.0F;
      if (pot) {
         this.put("pot_empty", this.s.at(stove), stoveLight);
         if (v.water() > 0.0F) {
            boolean stew = plan != null && plan.recipe().equals("stewed_tatoes");
            int shade = v.broth() < 0.2F ? -1 : (v.broth() < 0.5F ? 0 : (v.broth() < 0.8F ? 1 : (stew ? 3 : 2)));
            float tremble = heat > 0.0F && !this.still ? sin(this.t * 9.0F) * 0.003F * heat : 0.0F;
            this.put(shade < 0 ? "water_disc" : "broth_disc_" + shade, this.s.at(stove.add(0.0, level + tremble, 0.0)), stoveLight);
         }
      } else if (skillet) {
         this.put("skillet", this.s.at(stove.add(0.0, toss * 0.05, 0.0)).rotateY((float) (-Math.PI / 2)).rotateZ(-toss * 0.16F), stoveLight);
      } else {
         this.put("pot_empty", this.s.at(stove), stoveLight);
      }

      boolean mortarAway = v.carried().equals("mortar");
      if (!mortarAway) {
         this.mortar(this.s.at(this.anchor("mortar")), v.mortar(), v.mortarLevel(), this.light("mortar"));
      }

      if (!v.tool().equals("knife")) {
         this.put("knife", this.knifeRest(), this.light("board"));
      }

      float ladling = before != null && before.kind() == KitchenPlan.Kind.PUT && before.part().equals("serve") && pot
         ? clamp((this.tick - this.cook.changed()) / 14.0)
         : 1.0F;
      boolean ladled = ladling < 1.0F;
      if (!v.carried().equals("ladle") && !ladled) {
         this.put("ladle", this.ladleRest(), this.light("serve"));
      }

      List<KitchenView.Piece> pieces = v.pieces();
      int landing = pieces.size();
      if (before != null && before.kind() == KitchenPlan.Kind.PUT && arrive < 1.0F && !pieces.isEmpty()) {
         KitchenView.Piece last = pieces.getLast();
         if (last.part().equals(before.part())) {
            while (landing > 0 && pieces.get(landing - 1).part().equals(last.part()) && pieces.get(landing - 1).mesh().equals(last.mesh())) {
               landing--;
            }
         }
      }

      float browning = v.pan().equals("raw") && now != null && now.kind() == KitchenPlan.Kind.WAIT
         ? clamp(1.0 - (this.cook.ready() - this.tick) / now.amount())
         : 0.0F;
      Map<String, Integer> rows = new HashMap<>();
      int inVessel = 0;

      for (KitchenView.Piece p : pieces) {
         if (p.part().equals("vessel") && p.scale() >= 0.02F) {
            inVessel++;
         }
      }

      for (int i = 0; i < pieces.size(); i++) {
         KitchenView.Piece px = pieces.get(i);
         if (!(px.scale() < 0.02F)) {
            String part = px.part();
            String mesh = WHOLE.getOrDefault(px.mesh(), px.mesh());
            Vec3 base = this.anchor(part);
            Vec3 at = base.add(texel(px.dx()), px.dy(), texel(px.dz()));
            KitchenScene.Glow c = this.light(part);
            float spin = Math.round(px.spin() / (float) (Math.PI / 2)) * (float) (Math.PI / 2);
            float turnOver = 0.0F;
            float red = 1.0F;
            float green = 1.0F;
            float blue = 1.0F;
            int row = rows.merge(part, 1, Integer::sum) - 1;
            if (part.startsWith("ing") && mesh.endsWith("_whole")) {
               spin++;
            }

            if (part.equals("vessel") && pot) {
               float sink = mesh.equals("tato_whole") ? 0.075F : 0.0375F;
               float life = this.still ? 0.0F : 0.4F + heat;
               at = new Vec3(at.x, stove.y + Math.max(px.dy(), level - sink) + sin(this.t * 2.3 + i * 1.7) * 0.007 * life, at.z);
               spin = px.spin() + sin(this.t * 0.7 + i) * 0.25F * life;
            } else if (part.equals("vessel")) {
               at = new Vec3(base.x, stove.y + 0.0625 + toss * 0.3, base.z + (inVessel > 1 ? (row - 1) * 3.25 * 0.0625 : 0.0));
               spin = 0.0F;
               turnOver = v.pan().equals("flipping") && !this.still ? (float) Math.PI * (1.0F - v.flipPhase()) : 0.0F;
               if (browning > 0.0F) {
                  red = 1.0F - 0.04F * browning;
                  green = 1.0F - 0.16F * browning;
                  blue = 1.0F - 0.4F * browning;
               }

               if (heat > 0.0F && !this.still) {
                  at = at.add(sin(this.t * 31.0F + i * 2) * 0.0015 * heat, 0.0, Math.cos(this.t * 27.0F + i) * 0.0015 * heat);
               }
            } else if (part.equals("mortar")) {
               boolean sprig = mesh.equals("moguro_sprig");
               at = new Vec3(
                  base.x + (sprig ? (row - 1) * 2 * 0.0625F : 0.0F),
                  base.y + (liquidMortar ? mortarSurface - 0.0125 : (sprig ? 0.25 : 0.2F)),
                  base.z + (sprig ? 0.0 : (row - 1) * 2.5 * 0.0625)
               );
               spin = 0.0F;
            }

            if (i >= landing) {
               at = hand.lerp(at, arrive).add(0.0, Math.sin(Math.PI * arrive) * 0.1, 0.0);
            }

            Matrix4f m = this.s.at(at).rotateY(spin);
            if (turnOver != 0.0F) {
               m.translate(0.0F, 0.03F, 0.0F).rotateX(turnOver).translate(0.0F, -0.03F, 0.0F);
            }

            FieldArtwork.lit(mesh, m.scale(px.scale()), c.light, red, green, blue, c.flash);
         }
      }

      KitchenScene.Pose jug = this.jugRest();
      KitchenScene.Pose pestle = this.pestleRest();
      KitchenScene.Pose spoon = this.spoonRest();
      Vec3 stream = null;
      Vec3 streamEnd = null;
      String tool = v.tool();
      String toolPart = v.toolPart();
      float ease = smooth(worked / 6.0);
      if (tool.equals("knife")) {
         float phase = v.toolPhase();
         float strike = phase <= 0.0F ? 0.0F : (phase < 0.35F ? smooth(phase / 0.35) : 1.0F - smooth((phase - 0.35) / 0.65));
         if (this.still) {
            strike = 0.0F;
         }

         int beats = this.cook == null ? 1 : this.cook.beats();
         KitchenScene.Pose ready = new KitchenScene.Pose(
            this.anchor(toolPart).add((3.125 - 1.5 * beats) * 0.0625, 0.1 + 0.15 * (1.0F - strike), 0.03),
            new Quaternionf().rotateX((float) (Math.PI / 2) - 0.42F * (1.0F - strike))
         );
         this.put("knife", beats == 0 ? blend(this.knifeRest(), ready, arrive) : ready, this.light(toolPart));
      } else if (tool.equals("pestle") || tool.equals("spoon")) {
         boolean grind = tool.equals("pestle");
         boolean inPot = toolPart.equals("vessel");
         double angle = worked * (float) (Math.PI * 2) / (grind ? 11 : 15);
         double radius = inPot ? 0.11 : (grind ? 0.075 : 0.085);
         double low = inPot ? level - 0.06 : (grind ? 0.2F + Math.abs(Math.sin(angle * 1.5)) * 0.03 : Math.max(0.2F, mortarSurface - 0.06));
         KitchenScene.Pose work = new KitchenScene.Pose(
            this.anchor(toolPart).add(Math.cos(angle) * radius, low, Math.sin(angle) * radius),
            new Quaternionf().rotateY((float)(-angle)).rotateZ(grind ? -0.3F : -0.36F)
         );
         if (grind) {
            pestle = blend(pestle, work, ease);
         } else {
            spoon = blend(spoon, work, ease);
         }
      } else if (tool.equals("jug")) {
         boolean overPot = toolPart.equals("vessel");
         float go = smooth(worked / 4.0);
         float tilt = running ? smooth((worked - 2.0) / 4.0) : 0.25F;
         Quaternionf turn = new Quaternionf().rotateY((float) Math.PI).rotateZ(1.08F * tilt);
         Vec3 over = this.anchor(toolPart).add(overPot ? -0.27 : -0.25, overPot ? 0.5 : 0.42, 0.02);
         jug = new KitchenScene.Pose(hand.lerp(over, go), turn);
         if (running && tilt > 0.5F) {
            Vector3f lip = turn.transform(new Vector3f(-0.18125F, 0.4125F, 0.0F));
            stream = jug.at.add(lip.x, lip.y, lip.z);
            streamEnd = new Vec3(stream.x + 0.02, this.anchor(toolPart).y + (overPot ? level : mortarSurface), stream.z);
         }
      } else if (v.carried().equals("jug")) {
         jug = new KitchenScene.Pose(this.anchor("jug").lerp(hand, arrive).add(0.0, Math.sin(Math.PI * arrive) * 0.1, 0.0), new Quaternionf());
      } else if (before != null && before.kind() == KitchenPlan.Kind.HOLD && before.cue().equals("pour") && !before.part().equals("serve") && arrive < 1.0F) {
         Vec3 from = this.anchor(before.part()).add(-0.26, 0.45, 0.02);
         jug = new KitchenScene.Pose(from.lerp(this.anchor("jug"), arrive), new Quaternionf().rotateY((float) Math.PI).slerp(new Quaternionf(), arrive));
      }

      this.put("jug", jug, this.light("jug"));
      this.put("pestle", pestle, this.light("mortar"));
      this.put("spoon", spoon, this.light(tool.equals("spoon") ? toolPart : "serve"));
      if (stream != null) {
         this.pour("cube_water", stream, streamEnd, 1.7F);
      }

      Vec3 serve = this.anchor("serve");
      KitchenScene.Glow serveLight = this.light("serve");
      boolean flask = v.dishware().equals("flask");
      boolean served = !v.dish().isEmpty();
      if (ladled) {
         KitchenScene.Pose tipped = new KitchenScene.Pose(serve.add(0.1, 0.3, 0.0), new Quaternionf().rotateZ(1.0F));
         Vector3f lip = tipped.turn.transform(new Vector3f(-0.09375F, 0.125F, 0.0F));
         if (ladling < 0.6F) {
            this.pour("cube_broth", tipped.at.add(lip.x, lip.y, lip.z), serve.add(0.0, 0.12, 0.0), 1.6F);
         }

         this.put("ladle", blend(tipped, this.ladleRest(), smooth((ladling - 0.6) * 2.5)), serveLight);
      }

      float settle = served && !flask && !this.still ? 0.02F * sin(Math.PI * v.dishFill()) : 0.0F;
      if (flask) {
         float fill = v.dishFill();
         this.put("flask_open", this.s.at(serve), serveLight);
         if (fill > 0.3F) {
            this.put("juice_dab", this.s.at(serve.add(0.0, 0.502, 0.0)), serveLight);
         }

         if (fill >= 1.0F) {
            this.put(
               "stopper", this.s.at(serve.add(0.0, 0.5 + (now != null && now.kind() == KitchenPlan.Kind.PICK ? 0.09 * (1.0F - arrive) : 0.0), 0.0)), serveLight
            );
         }
      } else if (v.dishware().equals("plate")) {
         this.put("plate", this.s.at(serve), serveLight);
         if (served) {
            this.put("meal_" + v.dish(), this.s.at(serve.add(0.0, 0.0625F + settle, 0.0)), serveLight);
         }
      } else if (served) {
         this.put("meal_" + v.dish(), this.s.at(serve.add(0.0, settle, 0.0)), serveLight);
      } else {
         this.put("bowl", this.s.at(serve), serveLight);
      }

      if (served && !flask && !this.still) {
         Vector3f tone = this.colourAt(serve);

         for (int j = 0; j < 3; j++) {
            float u = (this.t * 0.3F + j / 3.0F) % 1.0F;
            this.puff(
               serve.add(sin(j * 2.4 + u * 3.0F) * 0.05, 0.2 + u * 0.34, Math.cos(j * 2.4 + u * 2.0F) * 0.05),
               0.09F + 0.16F * u,
               0.95F * tone.x,
               0.93F * tone.y,
               0.88F * tone.z,
               0.22F * sin(Math.PI * u),
               1
            );
         }
      }

      if (mortarAway && v.mortarTilt() > 0.0F) {
         float angle = 0.8F * smooth(v.mortarTilt());
         Vec3 feet = actor == null ? KitchenParts.STAND : actor.getPosition(this.s.partial);
         Vec3 to = new Vec3(serve.x - feet.x, 0.0, serve.z - feet.z).normalize();
         Vec3 side = new Vec3(to.z, 0.0, -to.x);
         Quaternionf turn = new Quaternionf().rotateY((float)Math.atan2(-side.z, side.x)).rotateZ(-angle);
         Vector3f lip = turn.transform(new Vector3f(0.2875F, 0.3125F, 0.0F));
         Vec3 over = hand.lerp(serve.add(-lip.x - side.x * 0.0625, 0.71875 - lip.y, -lip.z - side.z * 0.0625), smooth(v.mortarTilt() * 2.5));
         Matrix4f m = this.s.at(over).rotate(turn);
         this.put("mortar", new Matrix4f(m), serveLight);
         float surface = 2.0F + 2.75F * v.mortarLevel();
         float across = Math.min(4.0F, surface + 1.0F) / 4.0F;
         if (v.mortarLevel() > 0.03F) {
            this.put("juice_disc", m.translate(0.0F, surface * 0.0625F, 0.0F).scale(across, 1.0F, across), serveLight);
         }

         if (running && v.mortarTilt() >= 0.4F && v.mortarLevel() > 0.02F) {
            this.pour("cube_juice", over.add(lip.x, lip.y, lip.z), serve.add(0.0, 0.46875, 0.0), 1.8F);
         }
      } else if (!v.carried().isEmpty() && !v.carried().equals("jug")) {
         Vec3 from = before != null && before.kind() == KitchenPlan.Kind.TAKE && arrive < 1.0F ? this.anchor(before.part()).add(0.0, 0.05, 0.0) : hand;
         this.carry(v, from.lerp(hand, arrive).add(0.0, Math.sin(Math.PI * arrive) * 0.1, 0.0));
      }

      if (heat > 0.0F) {
         this.fire(v, stove, heat, level, pot);
      }
   }

   private void carry(KitchenView v, Vec3 at) {
      KitchenScene.Glow c = this.lightAt(at);
      String mesh = v.carried();
      switch (mesh) {
         case "mortar":
            this.mortar(this.s.at(at), v.mortar(), v.mortarLevel(), c);
            break;
         case "jug":
            this.put("jug", this.s.at(at), c);
            break;
         case "ladle":
            this.put("ladle", this.s.at(at), c);
            this.put("broth_dab", this.s.at(at.add(0.0, 0.09375, 0.0)), c);
            this.drip("cube_broth", at);
            break;
         default:
            this.put(mesh, this.s.at(at.add(0.0, this.still ? 0.0 : sin(this.t * 3.0F) * 0.006, 0.0)), c);
            if (mesh.equals("slice_coated")) {
               this.drip("cube_batter", at);
            }
      }
   }

   private void drip(String mesh, Vec3 from) {
      KitchenScene.Glow c = this.lightAt(from);
      if (!this.still) {
         for (int j = 0; j < 3; j++) {
            float u = (this.t * 1.7F + j / 3.0F) % 1.0F;
            float k = 0.022F * (1.0F - 0.5F * u);
            this.put(mesh, this.s.at(from.add(sin(j * 2.4) * 0.02, -0.34 * u * u, Math.cos(j * 2.4) * 0.02)).scale(k, 0.034F, k), c);
         }
      }
   }

   private void pour(String mesh, Vec3 from, Vec3 to, float width) {
      Vec3 fall = to.subtract(from);
      float length = (float)fall.length();
      if (!(length < 0.01F)) {
         KitchenScene.Glow c = this.lightAt(to);
         Quaternionf along = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), fall.normalize().toVector3f());
         this.put(mesh, this.s.at(from.lerp(to, 0.5)).rotate(along).scale(0.022F * width, length, 0.022F * width), c);
         if (!this.still) {
            for (int j = 0; j < 4; j++) {
               float u = (this.t * 2.6F + j / 4.0F) % 1.0F;
               float k = 0.014F * (1.0F - u) * width;
               this.put(mesh, this.s.at(to.add(sin(j * 2.4) * 0.05 * u, 0.06 * sin(Math.PI * u), Math.cos(j * 2.4) * 0.05 * u)).scale(k), c);
            }
         }
      }
   }

   private void fire(KitchenView v, Vec3 stove, float heat, float level, boolean pot) {
      float flicker = this.still ? 1.0F : 0.86F + 0.14F * sin(this.t * 11.3) * sin(this.t * 7.1 + 1.0);
      int frame = this.still ? 0 : (int)(this.t * 9.0F);
      double ring = pot ? 0.37 : 0.36;

      for (int j = 0; j < 6; j++) {
         double a = j * (float) (Math.PI * 2) / 6.0F + 0.35;
         float lick = this.still ? 1.0F : 0.78F + 0.22F * sin(this.t * 12.7 + j * 2.1);
         float tall = (pot ? 0.34F : 0.22F) * lick * (0.5F + 0.5F * heat);
         Vec3 foot = stove.add(Math.cos(a) * ring, -0.06 + tall * 0.38, Math.sin(a) * ring * 0.82);
         Quaternionf facing = this.s.mc.gameRenderer.mainCamera().rotation();
         FieldArtwork.soft("puff", this.s.at(foot).rotate(facing).scale(0.15F, tall, 1.0F), 1.0F, 0.5F, 0.16F, 0.85F * heat, 1, true);
         FieldArtwork.soft(
            "puff", this.s.at(foot.add(0.0, -tall * 0.16, 0.0)).rotate(facing).scale(0.08F, tall * 0.6F, 1.0F), 1.0F, 0.86F, 0.42F, 0.8F * heat, 2, true
         );
      }

      for (int j = 0; j < 3; j++) {
         float lick = this.still ? 1.0F : 0.8F + 0.2F * sin(this.t * 10.1 + j * 2.6);
         FieldArtwork.soft(
            "flame_" + Math.floorMod(frame + j + 1, 3),
            this.s.at(stove.add((j - 1) * 0.17, -0.74, 0.1 - Math.abs(j - 1) * 0.05)).scale(0.42F, 0.56F * lick * heat, 0.42F),
            1.06F,
            1.0F,
            0.96F,
            0.85F * heat,
            1,
            false
         );
      }

      this.puff(stove.add(0.0, -0.46, 0.46), 1.3F, 1.0F, 0.52F, 0.2F, 0.6F * heat * flicker, 2);
      this.puff(stove.add(0.0, 0.02, 0.0), 1.1F, 1.0F, 0.56F, 0.22F, 0.42F * heat * flicker, 2);
      KitchenScene.Glow c = this.light("vessel");
      Vector3f tone = this.colourAt(stove);
      boolean water = pot && v.water() > 0.0F;
      if (water) {
         float boil = 0.35F + 0.65F * v.broth();

         for (int j = 0; j < 8; j++) {
            float u = (this.t * (0.7F + 0.9F * boil) + j * 0.618F) % 1.0F;
            float r = 0.05F + 0.14F * (j * 0.381F % 1.0F);
            float size = (0.02F + 0.026F * (j * 0.27F % 1.0F)) * smooth(u / 0.7) * (u > 0.88F ? 1.5F * (1.0F - u) / 0.12F : 1.0F) * heat;
            if (size > 0.001F) {
               this.put(
                  "bubble",
                  this.s
                     .at(
                        stove.add(
                           Math.cos(j * 2.4 + (int)(this.t * 0.7F + j) * 1.3) * r, level + size * 0.5, Math.sin(j * 2.4 + (int)(this.t * 0.7F + j) * 1.3) * r
                        )
                     )
                     .scale(size),
                  c
               );
            }
         }
      } else if (!v.pan().equals("empty")) {
         for (int jx = 0; jx < 6; jx++) {
            float u = (this.t * 3.1F + jx * 0.618F) % 1.0F;
            float size = 0.014F * sin(Math.PI * u) * heat;
            double a = jx * 2.4 + (int)(this.t * 3.1F + jx * 0.618F) * 1.7;
            if (size > 0.001F) {
               FieldArtwork.lit(
                  "bubble", this.s.at(stove.add(Math.cos(a) * 0.15, 0.0925 + u * 0.05, Math.sin(a) * 0.15)).scale(size), c.light, 1.0F, 0.93F, 0.7F, 0.0F
               );
            }
         }
      }

      int wisps = water ? 7 : 4;
      float body = (water ? 0.34F + 0.3F * v.broth() : (v.pan().equals("empty") ? 0.0F : 0.3F)) * heat;

      for (int jxx = 0; jxx < wisps; jxx++) {
         float u = (this.t * 0.34F + (float)jxx / wisps) % 1.0F;
         float drift = 0.05F + 0.13F * u;
         this.puff(
            stove.add(sin(jxx * 2.4 + u * 3.1) * drift, (water ? 0.44 : 0.14) + u * 0.7, Math.cos(jxx * 2.4 + u * 2.3) * drift),
            0.18F + 0.36F * u,
            0.96F * tone.x,
            0.94F * tone.y,
            0.9F * tone.z,
            body * sin(Math.PI * Math.sqrt(u)),
            1
         );
      }
   }

   private record Glow(int light, float flash) {
   }

   private record Pose(Vec3 at, Quaternionf turn) {
   }
}
