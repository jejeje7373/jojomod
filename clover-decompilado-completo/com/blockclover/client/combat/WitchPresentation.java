package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.WitchBook;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterStance;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldevent.WitchFlight;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class WitchPresentation {
   private static final Identifier ATLAS = BlockClover.id("world_event/witch.png");
   private static final ContextKey<WitchPresentation.Rider> RIDER = new ContextKey(BlockClover.id("event_witch_rider"));
   private static final Map<CloverPerson, ComboOneMotion.Pose> POSES = new WeakHashMap<>();
   private static final String[] BONES = new String[]{
      "biped",
      "bipedBody",
      "bipedHead",
      "bipedRightArm",
      "bipedRightForearm",
      "bipedLeftArm",
      "bipedLeftForearm",
      "bipedRightLeg",
      "bipedRightShin",
      "bipedLeftLeg",
      "bipedLeftShin"
   };
   private static final float RAD = (float) (Math.PI / 180.0);
   private static final float[] ZERO = new float[3];
   private static final Map<String, float[]> MESH = new HashMap<>();
   private static WitchPresentation.Stances stances;
   private static long propFrames;

   public static long propFrames() {
      return propFrames;
   }

   private WitchPresentation() {
   }

   public static float gripError(CloverPerson person, boolean right) {
      ComboOneMotion.Pose pose = POSES.get(person);
      if (pose == null) {
         return Float.NaN;
      } else {
         Vector3f actual = palm(pose, right);
         pose.boneRotation(0).transformInverse(actual);
         return right ? actual.distance(0.15F, 16.1F, -2.85F) : actual.distance(-1.43F, 16.53F, -3.93F);
      }
   }

   private static Vector3f palm(ComboOneMotion.Pose pose, boolean right) {
      String forearm = right ? "bipedRightForearm" : "bipedLeftForearm";
      return pose.boneMatrix(forearm, 13.3F, new Matrix4f()).transformPosition(new Vector3f(right ? 6.0F : -6.0F, 13.3F, 0.0F));
   }

   public static void register(IEventBus bus) {
      bus.addListener(e -> e.addListener(BlockClover.id("witch_raid"), WitchPresentation::reload));
   }

   private static void reload(ResourceManager manager) {
      try {
         for (String id : new String[]{"hat", "broom", "book"}) {
            try (BufferedReader reader = manager.openAsReader(BlockClover.id("world_event/" + id + ".geo.json"))) {
               MESH.put(id, CloverDemonSlayerModel.localVertices(CloverGeoMesh.build(JsonParser.parseReader(reader).getAsJsonObject()), false));
            }
         }

         try (BufferedReader reader = manager.openAsReader(BlockClover.id("world_event/witch_raid.json"))) {
            stances = (WitchPresentation.Stances)new Gson().fromJson(reader, WitchPresentation.Stances.class);
         }
      } catch (IOException var12) {
         throw new UncheckedIOException("Reading the Hage witch art", var12);
      }
   }

   public static AABB culling(CloverPerson person, AABB ordinary) {
      if (person.witchFlightStart() < 0L) {
         return ordinary;
      } else {
         AABB full = ordinary.inflate(1.9, 0.6, 1.9);
         long since = person.witchCastStart();
         if (since >= 0L && person.level().getGameTime() - since <= WitchFlight.THREAD_WINDUP + 12) {
            full = full.minmax(new AABB(person.witchTarget()).inflate(WitchFlight.THREAD_RADIUS + 1.0)).minmax(AABB.ofSize(origin(person), 1.0, 1.0, 1.0));
         }

         return full;
      }
   }

   private static WitchPresentation.Spell spell(CloverPerson person) {
      if (person.witchThread()) {
         return WitchPresentation.Spell.THREAD;
      } else {
         CastStartPayload cast = ClientCasts.active(person.getId(), person.level().getGameTime());
         return cast != null && WitchPresentation.Spell.RAKE.moveId.equals(cast.moveId()) ? WitchPresentation.Spell.RAKE : WitchPresentation.Spell.ASH;
      }
   }

   private static Vec3 origin(CloverPerson person) {
      BlockPos base = person.witchTarget();
      BlockPos delta = person.witchOrigin16();
      return new Vec3(base.getX() + delta.getX() / 16.0, base.getY() + delta.getY() / 16.0, base.getZ() + delta.getZ() / 16.0);
   }

   public static void extract(CloverPerson person, AvatarRenderState state) {
      if (person.witchFlightStart() >= 0L && stances != null) {
         double now = (double)person.level().getGameTime() + state.partialTick;
         double age = person.witchFlightAge(now);
         int lane = person.witchLane();
         WitchFlight.Sample flight = WitchFlight.sample(lane, age);
         state.setRenderData(RIDER, new WitchPresentation.Rider(age, lane, flight, WitchBook.sample(person, now)));
         double elapsed = person.witchCastStart() < 0L ? -1.0 : now - person.witchCastStart();
         WitchPresentation.Spell spell = elapsed < 0.0 ? WitchPresentation.Spell.ASH : spell(person);
         int windup = spell.windup;
         double release = elapsed < 0.0 ? 0.0 : Math.max(0.0, Math.sin(Math.min(1.0, elapsed / (windup + 8)) * Math.PI));
         boolean finishingThread = spell == WitchPresentation.Spell.THREAD && elapsed >= 0.0 && elapsed <= windup;
         FighterStance stance = (FighterStance)person.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
         boolean resting = state.walkAnimationSpeed < 0.03F
            && person.hurtTime == 0
            && (stance == null || !stance.engaged() && !stance.active() && stance.act() == 0)
            && (flight.mounted() || ClientCasts.active(person.getId(), person.level().getGameTime()) == null);
         if (flight.mounted() || finishingThread || resting || state.getRenderData(CharacterRenderer.COMBO_ONE) == null) {
            ComboOneMotion.Pose pose = POSES.computeIfAbsent(person, ignored -> ComboOneMotion.writable());
            poseInto(pose, flight, lane, age, release, spell.castDegrees());
            CharacterRenderer.poseArticulated(state, pose, "ue_npc_event_witch");
            if (flight.mounted()) {
               state.bodyRot = person.getYRot(state.partialTick);
            }
         }
      }
   }

   private static void poseInto(ComboOneMotion.Pose pose, WitchFlight.Sample flight, int lane, double age, double release, Map<String, float[]> castDegrees) {
      for (int i = 0; i < WitchPresentation.Spine.HEIGHTS.length; i++) {
         pose.spineOffset(i).set(0.0F, WitchPresentation.Spine.HEIGHTS[i], 0.0F);
      }

      pose.boneRotation(0).rotationZ(flight.bank() * (float) (Math.PI / 180.0));
      float[] angles = new float[3];

      for (int i = 2; i < BONES.length; i++) {
         String name = BONES[i];
         float[] rider = stances.riderDegrees.getOrDefault(name, ZERO);
         float[] foot = stances.footDegrees.getOrDefault(name, ZERO);
         float[] cast = castDegrees.get(name);
         double land = flight.landing();
         boolean leftLeg = i >= 9;
         boolean rightLeg = i == 7 || i == 8;
         double bend = leftLeg ? Math.max(0.0, 1.0 - land * 1.75) : (rightLeg ? Math.min(1.0, (1.0 - land) * 1.72) : 1.0 - land);

         for (int j = 0; j < 3; j++) {
            double rest = foot[j] + (j == 0 && name.endsWith("Arm") ? 3.0 * Math.sin(age * 0.075 + lane) : 0.0);
            double value = bend * rider[j] + (1.0 - bend) * rest;
            if (cast != null) {
               value += (cast[j] - value) * release;
            }

            if (rightLeg && j == 2) {
               value += 20.0 * Math.sin(Math.PI * land);
            }

            angles[j] = (float)value * (float) (Math.PI / 180.0);
         }

         pose.boneRotation(i).rotationZYX(angles[2], angles[1], angles[0]);
      }
   }

   public static void props(AvatarRenderState state, ComboOneMotion.Pose pose, PoseStack stack, SubmitNodeCollector collector, int light, int overlay) {
      WitchPresentation.Rider rider = (WitchPresentation.Rider)state.getRenderData(RIDER);
      if (rider != null) {
         propFrames++;
         stack.pushPose();
         stack.scale(0.0625F, 0.0625F, 0.0625F);
         stack.pushPose();
         stack.mulPose(pose.boneMatrix("bipedHead", 24.0F, new Matrix4f()));
         stack.translate(0.0, 24.4, 0.0);
         prop("hat", stack, collector, light, overlay, 1.0F);
         stack.popPose();
         stack.mulPose(new Quaternionf().rotationZ(rider.flight.bank() * (float) (Math.PI / 180.0)));
         if (rider.flight.mounted()) {
            double release = rider.flight.landing() > 0.8 ? Math.clamp(1.0 - rider.flight.altitude() / 0.29, 0.0, 1.0) : 0.0;
            stack.pushPose();
            stack.translate(0.0, -release * 0.18 * 16.0, release * 1.98 * 16.0);
            stack.mulPose(new Quaternionf().rotationX((float)release * 0.11F));
            prop("broom", stack, collector, light, overlay, (float)(1.0 - release));
            stack.popPose();
         }

         stack.translate(12.48, (1.36 + 0.05 * Math.sin(rider.age * 0.09 + rider.lane)) * 16.0, 2.72);
         stack.mulPose(new Quaternionf().rotationXYZ(-0.14F, (float)(0.55 + 0.12 * Math.sin(rider.age * 0.04)), -0.21F));
         prop("book", stack, collector, light, overlay, 1.0F);
         if (rider.bookLight() != null && MESH.containsKey("book") && !CharacterOutline.renderingShadowPass()) {
            WitchBook.submit(state.id, stack, MESH.get("book"), rider.bookLight());
         }

         stack.popPose();
      }
   }

   private static void prop(String id, PoseStack stack, SubmitNodeCollector collector, int light, int overlay, float alpha) {
      float[] vertices = MESH.get(id);
      if (vertices != null && !(alpha <= 0.0F)) {
         int color = Math.round(alpha * 255.0F) << 24 | 16777215;
         collector.submitCustomGeometry(
            stack,
            alpha < 1.0F ? RenderTypes.entityTranslucent(ATLAS) : RenderTypes.entityCutout(ATLAS),
            (transform, buffer) -> draw(vertices, transform, buffer, color, light, overlay)
         );
      }
   }

   static void draw(float[] vertices, Pose pose, VertexConsumer buffer, int color, int light, int overlay) {
      for (int n = 0; n < vertices.length; n += 8) {
         buffer.addVertex(pose, vertices[n], vertices[n + 1], vertices[n + 2])
            .setUv(vertices[n + 3], vertices[n + 4])
            .setColor(color)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, vertices[n + 5], vertices[n + 6], vertices[n + 7]);
      }
   }

   private record Rider(double age, int lane, WitchFlight.Sample flight, WitchBook.Light bookLight) {
   }

   private static enum Spell {
      ASH("witch_ash_volley", WitchFlight.ASH_WINDUP),
      THREAD("witch_thread_snare", WitchFlight.THREAD_WINDUP),
      RAKE("witch_cinder_rake", WitchFlight.RAKE_WINDUP);

      final String moveId;
      final int windup;

      private Spell(String moveId, int windup) {
         this.moveId = moveId;
         this.windup = windup;
      }

      Map<String, float[]> castDegrees() {
         Map<String, float[]> own = WitchPresentation.stances.castDegreesBySpell == null ? null : WitchPresentation.stances.castDegreesBySpell.get(this.moveId);
         return own != null ? own : WitchPresentation.stances.castDegrees;
      }
   }

   private static final class Spine {
      static final float[] HEIGHTS = ComboOneMotion.spineHeights();
   }

   private record Stances(
      Map<String, float[]> riderDegrees,
      Map<String, float[]> footDegrees,
      Map<String, float[]> castDegrees,
      Map<String, Map<String, float[]>> castDegreesBySpell
   ) {
   }
}
