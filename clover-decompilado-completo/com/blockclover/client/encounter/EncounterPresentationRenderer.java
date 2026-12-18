package com.blockclover.client.encounter;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.ceremony.CeremonyPortraits;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.SceneNpcMotion;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.combat.ComboOneMotion;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class EncounterPresentationRenderer {
   private static final Vector3f WHITE = new Vector3f(1.0F);
   private static final FightPresentation STYLE = FightPresentation.load();
   private static final Vector3f PREVIOUS_COLOR = FightPresentation.rgb("#ecf4ff");
   private static final EnumMap<ClientFightGroups.Gait, Matrix4f[][]> GAITS = new EnumMap<>(ClientFightGroups.Gait.class);
   private static int lastBodies;
   private static boolean lastBarrier;

   private EncounterPresentationRenderer() {
   }

   static void draw(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      ClientFightGroups.Arena arena = ClientFightGroups.arena();
      Collection<ClientFightGroups.Ghost> ghosts = ClientFightGroups.ghosts();
      List<ClientArenaBoundary> boundaries = ClientFightGroups.boundaries();
      lastBodies = 0;
      lastBarrier = false;
      if (mc.level != null && (arena != null || !ghosts.isEmpty() || !boundaries.isEmpty())) {
         Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
         Matrix4f clip = new Matrix4f(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix());
         double tick = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         lastBarrier = arena != null;
         if (!ClientFightGroups.previousGhost && !boundaries.isEmpty()) {
            ManaSealRenderer.render(
               clip,
               camera,
               event.getLevelRenderState().cameraRenderState.cullFrustum::isVisible,
               tick,
               boundaries,
               () -> drawGhosts(event, clip, camera, tick)
            );
         } else {
            if (arena != null) {
               Matrix4f local = local(arena.threshold(), camera).rotateY(arena.yaw());
               ManaBarrierRenderer.render(new Matrix4f(clip).mul(local), (float)(tick % 240000.0 / 20.0), STYLE.gate());
            }

            drawGhosts(event, clip, camera, tick);
         }
      }
   }

   private static void drawGhosts(AfterLevel event, Matrix4f clip, Vec3 camera, double tick) {
      Minecraft mc = Minecraft.getInstance();
      Collection<ClientFightGroups.Ghost> ghosts = ClientFightGroups.ghosts();
      if (!ghosts.isEmpty()) {
         if (ClientFightGroups.previousGhost) {
            previousGhosts(clip, camera, tick);
         } else {
            CeremonyPortraits portraits = new CeremonyPortraits(clip);
            FightPresentation.GhostStyle style = ClientFightGroups.flatGhostFill ? STYLE.ghost().flatFill() : STYLE.ghost();
            GhostWorldRenderer renderer = new GhostWorldRenderer(style, clip, event.getLevelRenderState().cameraRenderState.projectionMatrix);
            float day = (Float)mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F);
            boolean unshaded = !CharacterOutline.shaderPackInUse();

            for (ClientFightGroups.Ghost ghost : ghosts) {
               CloverAppearance look = ClientFightGroups.ghostAppearance(ghost.id());
               if (look != null) {
                  Vec3 feet = ghost.position(tick);
                  float raceScale = ClientFightGroups.ghostScale(ghost.id());
                  float scale = 0.9375F * raceScale;
                  double distance = style.distance(camera, feet, raceScale);
                  BlockPos at = BlockPos.containing(feet.x, feet.y + 0.15, feet.z);
                  float sky = mc.level.getBrightness(LightLayer.SKY, at) / 15.0F;
                  float light = Math.max(style.lightFloor(), Math.max(mc.level.getBrightness(LightLayer.BLOCK, at) / 15.0F, sky * day));
                  boolean flat = ClientFightGroups.flatGhostFill;
                  float interior = style.alpha() * style.interior(distance) * style.density() * (flat ? light : 1.0F);
                  float fillLight = flat ? 1.0F : (unshaded ? Math.max(light, style.fill().unshadedSkyFloor() * sky) : light);
                  float edge = style.edge(distance) * style.density();
                  float rimLight = unshaded ? Math.max(light, style.rim().unshadedSkyFloor() * sky) : light;
                  BiConsumer<Integer, Float> observer = ClientFightGroups.opacityObserver;
                  if (edge != 0.0F || interior != 0.0F) {
                     Matrix4f local = local(feet, camera).rotateY((float)Math.toRadians(180.0F - ghost.rotation(tick))).scale(scale);
                     GhostWorldRenderer.Pass pass = renderer.prepare(
                        local.m30(), local.m31(), local.m32(), scale, interior, fillLight, flat ? edge * rimLight : edge, flat ? 1.0F : rimLight, edge * light
                     );
                     if (pass != null) {
                        Matrix4f[] palette = palette(ghost, tick);
                        portraits.ghostMask(pass.tag, style.shade(), style.feetFade(), style.fill().low(), style.fill().levels(), style.fill().gamma());
                        if (CharacterRenderer.visitStoryPortrait(
                           look, (model, atlas, overhead) -> portraits.addArticulated(model, atlas, false, local, palette, WHITE)
                        )) {
                           renderer.add(pass);
                           lastBodies++;
                           if (observer != null) {
                              observer.accept(ghost.id(), interior);
                           }
                        }
                     }
                  } else if (observer != null) {
                     observer.accept(ghost.id(), 0.0F);
                  }
               }
            }

            renderer.draw(portraits);
         }
      }
   }

   private static void previousGhosts(Matrix4f clip, Vec3 camera, double tick) {
      CeremonyPortraits portraits = new CeremonyPortraits(clip);
      CharacterRenderer.visitAnonymousBody((model, atlas, overhead) -> {
         for (ClientFightGroups.Ghost ghost : ClientFightGroups.ghosts()) {
            Vec3 feet = ghost.position(tick);
            float opacity = 0.44F * STYLE.ghost().interior(STYLE.ghost().distance(camera, feet, 1.0F));
            if (opacity != 0.0F) {
               portraits.silhouette(PREVIOUS_COLOR, opacity, 0.35F);
               Matrix4f local = local(feet, camera).rotateY((float)Math.toRadians(180.0F - ghost.rotation(tick))).scale(0.9375F);
               portraits.addArticulated(model, atlas, false, local, palette(ghost, tick), WHITE);
               lastBodies++;
            }
         }
      });
      portraits.draw();
   }

   private static Matrix4f[] palette(ClientFightGroups.Ghost ghost, double tick) {
      double secs = tick / 20.0 + Math.floorMod(ghost.id(), 64) * 0.061;
      double transition = (tick - ghost.changed()) / 4.0;
      return transition < 1.0 && ghost.priorGait() != ghost.gait()
         ? SceneNpcMotion.playerPalette(ComboOneMotion.blend(pose(ghost.priorGait(), secs), pose(ghost.gait(), secs), (float)Math.max(0.0, transition)))
         : gaitPalette(ghost.gait(), secs);
   }

   private static String clip(ClientFightGroups.Gait gait) {
      return switch (gait) {
         case WALK -> "ue_melee_s2_walk_combat_f_0_loop_ip";
         case BACK -> "ue_melee_s2_walk_combat_b_180_loop_ip";
         case CROUCH -> "ue_crouch_loop";
         default -> "ue_melee_s2_idle_combat";
      };
   }

   private static Matrix4f[] gaitPalette(ClientFightGroups.Gait gait, double secs) {
      double duration = gait == ClientFightGroups.Gait.CROUCH ? ComboOneMotion.takeDuration(clip(gait)) : ComboOneMotion.locomotionDuration(clip(gait));
      Matrix4f[][] frames = GAITS.computeIfAbsent(gait, unused -> new Matrix4f[(int)Math.ceil(duration * 60.0)][]);
      int frame = (int)(secs % duration * 60.0);
      if (frames[frame] == null) {
         frames[frame] = SceneNpcMotion.playerPalette(pose(gait, frame / 60.0));
      }

      return frames[frame];
   }

   private static ComboOneMotion.Pose pose(ClientFightGroups.Gait gait, double secs) {
      if (gait == ClientFightGroups.Gait.CROUCH) {
         return ComboOneMotion.crouch(secs);
      } else {
         String id = clip(gait);
         return ComboOneMotion.sampleLocomotion(id, secs % ComboOneMotion.locomotionDuration(id), true);
      }
   }

   private static Matrix4f local(Vec3 feet, Vec3 camera) {
      return new Matrix4f().translation((float)(feet.x - camera.x), (float)(feet.y - camera.y), (float)(feet.z - camera.z));
   }

   static boolean drewPresentation() {
      return lastBodies > 0 && lastBarrier;
   }
}
