package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterPoseRules;
import com.blockclover.combat.FighterStance;
import com.blockclover.magic.CloverUnrealMove;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.context.ContextKey;
import net.neoforged.bus.api.IEventBus;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

public final class RoadFighterPresentation {
   static final ContextKey<FighterStance> STANCE = new ContextKey(BlockClover.id("road_fighter_props"));
   private static final String MODE_SWORD = "demon_slayer_sword";
   private static final JsonObject PLANS;
   private static final Map<String, RoadFighterPresentation.Prop> PROPS = new HashMap<>();
   private static final ContextKey<Boolean> RELEASED;

   private RoadFighterPresentation() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(
         e -> e.addListener(
            BlockClover.id("road_fighter_props"),
            (ResourceManagerReloadListener)resources -> {
               PROPS.clear();

               try {
                  try (BufferedReader reader = resources.openAsReader(BlockClover.id("road_props/props.json"))) {
                     for (Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                        String id = entry.getKey();
                        if (entry.getValue().isJsonObject() && !id.equals("demon_slayer_sword")) {
                           try (BufferedReader geo = resources.openAsReader(BlockClover.id("road_props/" + id + ".geo.json"))) {
                              CloverGeoMesh.Mesh mesh = CloverGeoMesh.build(JsonParser.parseReader(geo).getAsJsonObject());
                              PROPS.put(
                                 id,
                                 new RoadFighterPresentation.Prop(
                                    entry.getValue().getAsJsonObject(),
                                    BlockClover.id("textures/road_props/" + id + ".png"),
                                    CloverDemonSlayerModel.localVertices(mesh, false)
                                 )
                              );
                           }
                        }
                     }
                  }
               } catch (IOException var12) {
                  throw new UncheckedIOException(var12);
               }
            }
         )
      );
   }

   private static List<String> ids(@Nullable JsonElement value) {
      return value == null
         ? List.of()
         : (value.isJsonArray() ? value.getAsJsonArray().asList().stream().<String>map(JsonElement::getAsString).toList() : List.of(value.getAsString()));
   }

   private static JsonObject plan(FighterStance stance) {
      return PLANS.getAsJsonObject("kits").getAsJsonObject(stance.kit());
   }

   private static boolean modeSword(JsonObject plan) {
      JsonElement prop = plan.get("prop");
      return prop != null && prop.isJsonPrimitive() && "demon_slayer_sword".equals(prop.getAsString());
   }

   static boolean fixedGreatsword(FighterStance stance) {
      JsonObject p = plan(stance);
      return p != null && "greatsword".equals(p.get("set").getAsString()) && !modeSword(p);
   }

   static String guardClip(FighterStance stance) {
      JsonObject p = plan(stance);
      String set = p == null ? "melee" : p.get(p.has("guard") ? "guard" : "set").getAsString();
      return PLANS.getAsJsonObject("sets").getAsJsonObject(set).getAsJsonObject("guard").get("start").getAsString();
   }

   static boolean hasOptionTake(FighterStance stance) {
      return option(stance) != null;
   }

   @Nullable
   private static JsonObject option(FighterStance stance) {
      JsonObject p = plan(stance);
      return p != null && p.has("options") ? p.getAsJsonObject("options").getAsJsonObject(stance.option()) : null;
   }

   @Nullable
   static RoadFighterPresentation.Frame frame(FighterStance stance, double now) {
      JsonObject entry = option(stance);
      if (entry == null) {
         return null;
      } else {
         List<String> clips = ids(entry.get("take"));
         double fps = CloverUnrealMove.takeFps(clips.getFirst());
         double hit = 20.0 * entry.get("hit").getAsDouble() / fps;
         double hold = entry.has("hold") ? Math.min(hit, 20.0 * entry.get("hold").getAsDouble() / fps) : hit;
         double u = Math.max(0.0, now - stance.optionSince());
         double extra = stance.windup() - hit;
         double tau = extra < 0.0 ? u - extra : (u < hold ? u : (u < hold + extra ? hold : u - extra));
         double seconds = tau / 20.0;

         for (String clip : clips) {
            double duration = CloverUnrealMove.takeSeconds(clip);
            if (seconds <= duration) {
               return sample(clip, seconds);
            }

            seconds -= duration;
         }

         if (!entry.has("loop") || !stance.active() && (!(u >= stance.windup() - 0.5) || !(u <= stance.windup() + 2.0))) {
            if (FighterPoseRules.shouldHoldOptionTail(seconds)) {
               String last = clips.getLast();
               return sample(last, CloverUnrealMove.takeSeconds(last));
            } else {
               return null;
            }
         } else {
            String loop = entry.get("loop").getAsString();
            return sample(loop, seconds % CloverUnrealMove.takeSeconds(loop));
         }
      }
   }

   private static RoadFighterPresentation.Frame sample(String clip, double seconds) {
      return new RoadFighterPresentation.Frame(clip, seconds, ComboOneMotion.sampleFighterTake(clip, seconds));
   }

   public static boolean submit(
      AvatarRenderState state,
      ComboOneMotion.Pose pose,
      PoseStack stack,
      SubmitNodeCollector collector,
      int light,
      int overlay,
      @Nullable BiConsumer<Integer, String> weaponObserver
   ) {
      FighterStance stance = (FighterStance)state.getRenderData(STANCE);
      if (stance == null) {
         return false;
      } else {
         JsonObject p = plan(stance);
         if (p != null && p.has("prop") && !modeSword(p)) {
            JsonObject current = option(stance);
            List<String> specials = current == null ? List.of() : ids(current.get("prop"));

            for (String id : ids(p.get("prop"))) {
               RoadFighterPresentation.Prop prop = PROPS.get(id);
               if (prop != null) {
                  JsonObject def = prop.spec;
                  boolean named = specials.contains(id);
                  if (!def.has("option") || named && (!def.has("thrown") || !(Boolean)state.getRenderDataOrDefault(RELEASED, false))) {
                     String hand = def.has("hand") ? def.get("hand").getAsString() : "";
                     String mount = def.get("mount").getAsString();
                     if (named
                        || hand.isEmpty()
                        || !specials.stream().map(PROPS::get).filter(Objects::nonNull).anyMatch(other -> other.spec.get("hand").getAsString().equals(hand))) {
                        stack.pushPose();

                        try {
                           stack.scale(0.0625F, 0.0625F, 0.0625F);
                           if (mount.equals("track") && pose.hasWeaponTrack()) {
                              stack.mulPose(pose.swordMatrix(new Matrix4f()));
                           } else {
                              boolean body = mount.equals("body");
                              String bone = body ? "bipedBody" : "biped" + hand + "Forearm";
                              JsonArray at = def.getAsJsonArray("at");
                              float x = (body ? 0 : (hand.equals("Right") ? 6 : -6)) + at.get(0).getAsFloat();
                              float y = (body ? 24 : 18) + at.get(1).getAsFloat();
                              stack.mulPose(pose.boneMatrix(bone, y, new Matrix4f()));
                              stack.translate(x, y, at.get(2).getAsFloat());
                              JsonArray angle = def.getAsJsonArray("turn");
                              float rad = (float) (Math.PI / 180.0);
                              stack.mulPose(
                                 new Quaternionf()
                                    .rotationXYZ(rad * angle.get(0).getAsFloat(), rad * angle.get(1).getAsFloat(), rad * angle.get(2).getAsFloat())
                              );
                           }

                           collector.submitCustomGeometry(
                              stack,
                              RenderTypes.entityCutout(prop.texture),
                              (transform, buffer) -> CloverDemonSlayerModel.draw(prop.vertices, transform, buffer, light, overlay)
                           );
                           if (weaponObserver != null) {
                              weaponObserver.accept(state.id, id);
                           }
                        } finally {
                           stack.popPose();
                        }
                     }
                  }
               }
            }

            return true;
         } else {
            return false;
         }
      }
   }

   static void extract(AvatarRenderState state, FighterStance stance, double now) {
      if (!stance.kit().isEmpty()) {
         state.setRenderData(STANCE, stance);
         state.setRenderData(RELEASED, now >= stance.optionSince() + stance.windup());
      }
   }

   static {
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(RoadFighterPresentation.class.getResourceAsStream("/blockclover/fighter_takes.json")), StandardCharsets.UTF_8
         )) {
         PLANS = JsonParser.parseReader(reader).getAsJsonObject();
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }

      RELEASED = new ContextKey(BlockClover.id("road_prop_released"));
   }

   record Frame(String clip, double seconds, ComboOneMotion.Pose pose) {
   }

   private record Prop(JsonObject spec, Identifier texture, float[] vertices) {
   }
}
