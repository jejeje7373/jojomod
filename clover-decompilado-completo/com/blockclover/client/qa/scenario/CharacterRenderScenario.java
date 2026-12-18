package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

public final class CharacterRenderScenario implements ClientQaScenario {
   private static final String CAMERA_TAG = "clover_qa_cam";
   private static final String FIGURE_TAG = "clover_qa_figure";
   private static final String AS_PLAYER = "execute as @p at @s run ";
   private static final int LAB_FOV = 30;
   private static final String THREE_QUARTER = "~-2.83 ~1.60 ~4.045 -145.05 5.73";
   private int savedFov = 70;
   private long bodyBefore;
   private long armBefore;
   private Difficulty savedDifficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Local Asta by default, front/back/side, distance tiers and first-person sleeve; Yuno and Commoner presets";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   private static boolean drawsPlayer(Minecraft mc, CloverAppearance look) {
      int tier = CharacterRenderer.drawnTier(mc.player.getId());
      return look.equals(ClientAppearances.effective(mc.player.getUUID()))
         && tier >= 0
         && tier == CharacterRenderer.selectedTier(mc.player.getId())
         && Boolean.TRUE.equals(CharacterRenderer.isPacked(look, tier));
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      CloverAppearance asta = new CloverAppearance(1, "light", "asta", "ash", "round", "jade", "asta_black_bulls");
      CloverAppearance yuno = AppearanceCatalog.get().portraits().get("yuno");
      CloverAppearance commoner = AppearanceCatalog.get().portraits().get("commoner");
      script.command("overworld_stage", game, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");
      script.command("visible_player", game, 0.5F, "gamemode creative @a");
      script.action("clear_stage_of_hostiles", game, 0.6F, (mc, s) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.submit(() -> {
            this.savedDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.PEACEFUL, true);
         }).join();
      });
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.0F, "weather clear");
      script.command("clear_hand", game, 1.0F, "clear @a");
      script.command("face_south", game, 1.1F, "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 0");
      script.check("portrait_export", game, 1.2F, mc -> "d4_atelier".equals(AppearanceCatalog.get().defaultVariant()));
      script.check(
         "normal_render_path", game, 1.2F, mc -> CharacterRenderMode.get() == CharacterRenderMode.LOD && CharacterRenderPath.get() == CharacterRenderPath.NEW
      );
      script.action("third_person_front", game, 1.5F, (mc, s) -> {
         this.bodyBefore = CharacterRenderer.stats().bodySubmits();
         hideHud(mc, true);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         mc.player.setYBodyRot(0.0F);
      });
      script.check("synced_default_asta", game, 3.5F, mc -> asta.equals(ClientAppearances.stored(mc.player.getUUID())));
      script.check("asta_drawn_on_local_avatar", game, 4.0F, mc -> drawsPlayer(mc, asta));
      script.action("log_ready", game, 4.0F, (mc, s) -> s.log("ready: " + CharacterRenderer.stats() + "; " + AppearanceTextures.stats()));
      script.capture("asta_third_person_front", game, 4.5F);
      script.check("body_drawn", game, 4.6F, mc -> CharacterRenderer.stats().bodySubmits() > this.bodyBefore);
      script.action("third_person_back", game, 5.0F, (mc, s) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.capture("asta_third_person_back", game, 5.8F);
      script.command(
         "camera_stand",
         game,
         6.2F,
         "execute as @p at @s run summon minecraft:armor_stand ~-3 ~1.0 ~ {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"clover_qa_cam\"],Rotation:[-90f,8f]}"
      );
      script.action("camera_side", game, 7.0F, (mc, s) -> useCameraStand(mc, s));
      script.capture("asta_side", game, 7.8F);
      script.command("camera_three_quarter", game, 8.0F, "execute as @p at @s run tp @e[tag=clover_qa_cam] ~-2.83 ~1.60 ~4.045 -145.05 5.73");
      script.action("lab_fov", game, 8.1F, (mc, s) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         mc.options.fov().set(30);
      });
      script.capture("asta_three_quarter", game, 8.8F);
      script.action("game_fov", game, 9.0F, (mc, s) -> mc.options.fov().set(this.savedFov));
      script.action("first_person", game, 9.2F, (mc, s) -> {
         this.armBefore = CharacterRenderer.stats().armSubmits();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
      });
      script.capture("asta_first_person_arm", game, 10.2F);
      script.check("arm_drawn", game, 10.3F, mc -> CharacterRenderer.stats().armSubmits() > this.armBefore);
      script.command(
         "mannequin",
         game,
         10.5F,
         "execute as @p at @s run summon minecraft:mannequin ~ ~ ~3 {immovable:1b,hide_description:1b,Invulnerable:1b,Silent:1b,Rotation:[180f,0f],Tags:[\"clover_qa_figure\"]}"
      );
      script.action("hide_hud", game, 10.6F, (mc, s) -> hideHud(mc, true));
      script.check("mannequin_look_ready", game, 12.5F, mc -> CharacterRenderer.isReady(ClientAppearances.defaults()));
      script.capture("mannequin_3_blocks", game, 13.0F);
      script.command("remove_figure", game, 13.2F, "kill @e[tag=clover_qa_figure]");
      script.command("outfit_yuno", game, 13.5F, "execute as @p at @s run clover appearance preset yuno");
      script.action("camera_yuno", game, 13.6F, (mc, s) -> {
         useCameraStand(mc, s);
         mc.options.fov().set(30);
      });
      script.check("yuno_drawn", game, 15.5F, mc -> drawsPlayer(mc, yuno));
      script.capture("yuno_three_quarter", game, 16.0F);
      script.action("compare_emblem_without_outline", game, 16.05F, (mc, s) -> CharacterRenderMode.set(CharacterRenderMode.FULL));
      script.capture("yuno_no_outline", game, 16.35F);
      script.action("restore_lod", game, 16.4F, (mc, s) -> CharacterRenderMode.set(CharacterRenderMode.LOD));
      script.command("outfit_commoner", game, 16.5F, "execute as @p at @s run clover appearance preset commoner");
      script.check("commoner_drawn", game, 18.5F, mc -> drawsPlayer(mc, commoner));
      script.capture("commoner_three_quarter", game, 19.0F);
      script.command("reset_look", game, 19.2F, "clover appearance reset @a");
      script.check("reset_draws_asta", game, 20.4F, mc -> drawsPlayer(mc, asta) && CharacterRenderer.drawnTier(mc.player.getId()) == 0);

      for (int tier = 1; tier <= 2; tier++) {
         int targetTier = tier;
         float at = 21 + 3 * (tier - 1);
         script.action("distance_" + tier, game, at, (mc, s) -> {
            double[] thresholds = CharacterRenderer.switchDistances();
            double distance = targetTier == 1 ? (thresholds[0] + thresholds[1]) / 2.0 : thresholds[1] + 5.0;
            ClientAudit.Script.runCommand(mc, String.format(Locale.ROOT, "execute as @p at @s run tp @e[tag=clover_qa_cam] ~ ~1.0 ~%.3f 180 0", distance));
         });
         script.check("local_asta_tier_" + tier, game, at + 2.2F, mc -> drawsPlayer(mc, asta) && CharacterRenderer.drawnTier(mc.player.getId()) == targetTier);
         script.capture("asta_distance_tier_" + tier, game, at + 2.4F);
      }

      script.check("nothing_failed_open", game, 27.0F, mc -> CharacterRenderer.stats().failures() == 0);
      script.action("log_end", game, 27.1F, (mc, s) -> s.log("end: " + CharacterRenderer.stats() + "; " + AppearanceTextures.stats()));
      script.action("restore_view", game, 27.2F, (mc, s) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> server.setDifficulty(this.savedDifficulty, true));
         mc.options.fov().set(this.savedFov);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
      });
      script.command("remove_camera", game, 27.5F, "kill @e[tag=clover_qa_cam]");
      script.done(game, 28.0F);
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }

   private static void useCameraStand(Minecraft mc, ClientAudit.Script s) {
      List<ArmorStand> stands = mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(8.0), ArmorStand::isMarker);
      if (stands.isEmpty()) {
         s.fail("camera stand not found");
      } else {
         hideHud(mc, true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity((Entity)stands.get(0));
      }
   }
}
