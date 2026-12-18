package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class PersonalFightVisualScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final int GHOST = -81724;
   private final List<Integer> actors = new ArrayList<>();
   private Vec3 feet = Vec3.ZERO;
   private int passer;
   private int frames;
   private final Consumer<Post> frameListener = event -> this.frames++;
   private int fov;
   private boolean hud;
   private CameraType view;

   @Override
   public String description() {
      return "A pose-only outsider and mana gate across four world cameras on the Hage Tower Lane";
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(Post.class, this.frameListener);
      s.waitFor("entered_world", ClientAudit.AnyScreen.class, 0.2F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("enter_lane", GAME, 0.0F, (mc, audit) -> {
         this.fov = (Integer)mc.options.fov().get();
         this.view = mc.options.getCameraType();
         this.hud = mc.gui.hud.isHidden();
         if (!this.hud) {
            mc.gui.hud.toggle();
         }

         mc.options.fov().set(64);
         HageQa.onServer(mc, p -> {
            QuestQa.goTo(p, "lane");
            return null;
         });
      });
      s.waitFor("lane_ready", GAME, 0.0F, 45.0F, HageQa.settled(147.0, -200.5, 4));
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("hold_noon", GAME, 0.0F, "gamerule advance_time false");
      s.action("stage_lane", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();
         this.feet = ground(level, 148.5, -201.2);
         this.passer = this.actor(level, this.feet, "commoner", 120.0F);
         this.actor(level, ground(level, 152.5, -200.4), "revchi", 90.0F);
         this.actor(level, ground(level, 149.9, -198.8), "yuno", 80.0F);
         return null;
      }));
      s.action("warm_cast", GAME, 0.0F, (mc, audit) -> this.camera(mc, "first"));
      s.waitFor(
         "native_cast_loaded",
         GAME,
         2.0F,
         40.0F,
         mc -> this.frames >= 30
            && this.actors.stream().allMatch(idx -> mc.level.getEntity(idx) instanceof CloverPerson npc && CharacterRenderer.request(npc.appearance()))
      );
      String[] views = new String[]{"first", "shoulder", "side", "target", "gate"};

      for (boolean personal : List.of(false, true)) {
         if (personal) {
            s.action("return_to_entry", GAME, 0.0F, (mc, audit) -> this.camera(mc, "gate"));
            s.waitFor("entry_camera_settled", GAME, 0.0F, 20.0F, mc -> this.settled(mc, "gate"));
            s.action(
               "receive_presentation",
               GAME,
               0.0F,
               (mc, audit) -> {
                  HageQa.onServer(mc, p -> {
                     Entity e = p.level().getEntity(this.passer);
                     if (e != null) {
                        e.discard();
                     }

                     return null;
                  });
                  ClientFightGroups.setGhostLook(
                     -81724,
                     GhostLookPayload.key(
                        CloverAppearanceRules.defaults()
                           .with("hairStyle", "back_braid")
                           .with("outfit", "hage_linen_apron")
                           .with("raceMark", "elf_ears_long")
                           .with("squadRobe", "squad_crimson_lion")
                     )
                  );
                  ClientFightGroups.ghost(-81724, this.feet, 120.0F, true, false, false);
                  ClientFightGroups.setArena(new Vec3(161.5, this.feet.y, -200.5), 24.0F);
               }
            );
            s.check(
               "pose_only_without_entity",
               GAME,
               0.3F,
               mc -> mc.level.getEntity(-81724) == null && ClientFightGroups.hasGhost(-81724) && ClientFightGroups.hasArena()
            );
            s.waitFor("world_pass_drew_gate_and_body", GAME, 0.4F, 30.0F, mc -> ClientFightGroups.drewGhostAndBarrier());
            s.action(
               "world_render_configuration",
               GAME,
               0.0F,
               (mc, audit) -> audit.log(
                  "Encounter draw reached the main target, active shader pack = "
                     + CharacterOutline.shaderPackInUse()
                     + ", character render mode = "
                     + CharacterRenderMode.get().id()
               )
            );
         }

         for (String angle : views) {
            String id = (personal ? "personal_" : "public_") + angle;
            s.action("frame_" + id, GAME, 0.0F, (mc, audit) -> this.camera(mc, angle));
            s.waitFor("view_" + id, GAME, 0.3F, 20.0F, mc -> this.settled(mc, angle));
            s.capture(id, GAME, 0.2F);
         }
      }

      nearProbe(s, GAME);
      s.action("exit", GAME, 0.3F, (mc, audit) -> {
         ClientFightGroups.ghost(-81724, Vec3.ZERO, 0.0F, false, false, true);
         ClientFightGroups.setArena(null, 0.0F);
      });
      s.command("restore_clock", GAME, 0.4F, "gamerule advance_time true");
      s.check("cleared", GAME, 0.5F, mc -> !ClientFightGroups.hasGhost(-81724) && !ClientFightGroups.hasArena());
      s.done(GAME, 0.6F);
   }

   public static void nearProbe(ClientAudit.Script s, Class<?> screen) {
      int probe = -81725;
      int[] frames = new int[]{0};
      float[] alpha = new float[]{Float.NaN};
      CameraType[] original = new CameraType[1];
      s.action(
         "near_probe_camera",
         screen,
         0.1F,
         (mc, audit) -> {
            original[0] = mc.options.getCameraType();
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            ClientFightGroups.setGhostLook(
               probe,
               GhostLookPayload.key(
                  CloverAppearanceRules.defaults()
                     .with("hairStyle", "tied_back")
                     .with("outfit", "hage_slate_shawl")
                     .with("raceMark", "witch_hat_midnight")
                     .with("squadRobe", "squad_black_bulls")
               )
            );
            ClientFightGroups.observeGhostOpacity((idx, opacity) -> {
               if (idx == probe) {
                  frames[0]++;
                  alpha[0] = opacity;
               }
            });
         }
      );
      s.waitFor(
         "near_probe_at_eye",
         screen,
         0.2F,
         15.0F,
         mc -> mc.player != null && mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition()) < 0.25
      );

      for (double distance : new double[]{0.5, 1.3, 2.0, 3.5}) {
         String id = "near_" + Math.round(10.0 * distance);
         double k = Math.clamp((distance - 1.0) / 2.0, 0.0, 1.0);
         double expected = 0.62 * k * k * (3.0 - 2.0 * k);
         s.action("stage_" + id, screen, 0.1F, (mc, audit) -> {
            Vec3 camera = mc.gameRenderer.mainCamera().position();
            Vec3 look = mc.player.getLookAngle();
            Vec3 toward = new Vec3(look.x, 0.0, look.z).normalize();
            Vec3 body = camera.add(toward.scale(distance)).subtract(0.0, 1.6, 0.0);
            frames[0] = 0;
            ClientFightGroups.ghost(probe, body, mc.player.getYRot(), false, false, false);
         });
         s.waitFor("opacity_" + id, screen, 0.2F, 20.0F, mc -> frames[0] >= 8 && alpha[0] >= expected * 0.35 - 0.001 && alpha[0] <= expected + 0.001);
         s.action("measure_" + id, screen, 0.0F, (mc, audit) -> audit.log("Camera-to-body " + distance + " blocks, rendered opacity " + alpha[0]));
         s.capture(id, screen, 0.15F);
      }

      s.action("near_probe_end", screen, 0.2F, (mc, audit) -> {
         ClientFightGroups.observeGhostOpacity(null);
         ClientFightGroups.ghost(probe, Vec3.ZERO, 0.0F, false, false, true);
         mc.options.setCameraType(original[0]);
      });
   }

   private static Vec3 ground(ServerLevel level, double x, double z) {
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z)), z);
   }

   private int actor(ServerLevel level, Vec3 pos, String look, float yaw) {
      CloverPerson actor = CloverNpcs.spawnPerson(level, "", pos, yaw, true);
      if (actor == null) {
         throw new IllegalStateException("Failed to stage " + look);
      } else {
         actor.setLook(look);
         actor.setNoAi(true);
         actor.setYHeadRot(yaw);
         actor.setYBodyRot(yaw);
         this.actors.add(actor.getId());
         return actor.getId();
      }
   }

   private void camera(Minecraft mc, String angle) throws Exception {
      double x = switch (angle) {
         case "side" -> 147.4;
         case "target" -> 153.8;
         case "gate" -> 130.5;
         default -> 142.0;
      };

      double z = -200.5 + switch (angle) {
         case "side" -> 3.8;
         case "target" -> 2.0;
         default -> 0.0;
      };
      HageQa.onServer(mc, p -> {
         Vec3 here = ground(p.level(), x, z);
         Vec3 focus = angle.equals("gate") ? new Vec3(137.5, this.feet.y + 2.3, -200.5) : this.feet.add(0.4, 1.0, 0.7);
         Vec3 direction = focus.subtract(here.add(0.0, 1.62, 0.0));
         float yaw = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
         p.teleportTo(p.level(), x, here.y, z, Set.of(), yaw, pitch, true);
         return null;
      });
      CloverTaskCamera.setQaAllowFirstPerson(true);
      mc.options.setCameraType(angle.equals("shoulder") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
      this.frames = 0;
   }

   private boolean settled(Minecraft mc, String angle) {
      if (mc.player != null && this.frames >= 8) {
         double distance = mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition());
         boolean shoulder = angle.equals("shoulder");
         return mc.options.getCameraType().isFirstPerson() != shoulder && (shoulder ? distance > 2.0 : distance < 0.25);
      } else {
         return false;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      NeoForge.EVENT_BUS.unregister(this.frameListener);
      ClientFightGroups.ghost(-81724, Vec3.ZERO, 0.0F, false, false, true);
      ClientFightGroups.setArena(null, 0.0F);
      if (this.view != null) {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(this.view);
         mc.options.fov().set(this.fov);
         if (mc.gui.hud.isHidden() != this.hud) {
            mc.gui.hud.toggle();
         }

         IntegratedServer server = mc.getSingleplayerServer();
         if (mc.level != null && server != null) {
            ResourceKey<Level> key = mc.level.dimension();
            server.execute(() -> {
               ServerLevel level = server.getLevel(key);
               if (level != null) {
                  for (int id : this.actors) {
                     Entity actor = level.getEntity(id);
                     if (actor != null) {
                        actor.discard();
                     }
                  }
               }
            });
         }
      }
   }
}
