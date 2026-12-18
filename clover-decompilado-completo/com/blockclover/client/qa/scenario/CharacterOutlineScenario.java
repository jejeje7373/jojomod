package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.lwjgl.glfw.GLFW;

public final class CharacterOutlineScenario implements ClientQaScenario {
   private static final String CAMERA_TAG = "clover_qa_cam";
   private static final String AS_PLAYER = "execute as @p at @s run ";
   private static final int LAB_FOV = 30;
   private static final String THREE_QUARTER_POS = "~-2.458 ~1.387 ~3.517";
   private static final String THREE_QUARTER = "~-2.458 ~1.387 ~3.517 -145.05 5.73";
   private CharacterRenderMode savedMode = CharacterRenderMode.DEFAULT;
   private int savedFov = 70;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private long passesBefore;

   @Override
   public String description() {
      return "Character outline: 1080p three-quarter without and with the outline, from 16 blocks, and behind a block";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      CloverAppearance asta = CloverAppearanceRules.defaults()
         .with("skinTone", "light")
         .with("hairStyle", "spiky")
         .with("hairColor", "ash")
         .with("eyeShape", "round")
         .with("eyeColor", "jade")
         .with("outfit", "asta_black_bulls");
      script.action("window_1080p", game, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      });
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.0F, "weather clear");
      script.command("clear_hand", game, 1.0F, "clear @a");
      script.command("face_south", game, 1.1F, "execute as @p at @s run tp @s ~ ~ ~ 0 0");

      for (String field : List.of("skinTone", "hairStyle", "hairColor", "eyeShape", "eyeColor", "outfit")) {
         script.command("look_" + field, game, 1.2F, "execute as @p at @s run clover appearance set " + field + " " + asta.get(field));
      }

      script.command(
         "camera_stand",
         game,
         1.4F,
         "execute as @p at @s run summon minecraft:armor_stand ~-2.458 ~1.387 ~3.517 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"clover_qa_cam\"],Rotation:[-145.05f,5.73f]}"
      );
      script.action("modes_full", game, 2.0F, (mc, s) -> {
         this.savedMode = CharacterRenderMode.get();
         this.savedFov = (Integer)mc.options.fov().get();
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         hideHud(mc);
         mc.player.setYBodyRot(0.0F);
      });
      script.action("camera_three_quarter", game, 2.4F, (mc, s) -> {
         useCameraStand(mc, s);
         mc.options.fov().set(30);
      });
      script.action("log_window", game, 4.0F, (mc, s) -> s.log("framebuffer " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()));
      script.check("look_ready", game, 4.0F, mc -> CharacterRenderer.isReady(asta));
      script.capture("outline_off_three_quarter", game, 4.5F);
      script.action("outline_on", game, 5.0F, (mc, s) -> {
         this.passesBefore = CharacterRenderer.stats().outlinePasses();
         CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE);
      });
      script.capture("outline_on_three_quarter", game, 6.0F);
      script.check("outline_drawn", game, 6.2F, mc -> CharacterRenderer.stats().outlinePasses() > this.passesBefore && !CharacterRenderer.stats().outlineOff());
      script.command("camera_far", game, 6.5F, "execute as @p at @s run tp @e[tag=clover_qa_cam] ~ ~1.5 ~16 180 3");
      script.action("game_fov", game, 6.6F, (mc, s) -> mc.options.fov().set(70));
      script.capture("outline_on_16_blocks", game, 7.6F);
      script.command("camera_back", game, 8.0F, "execute as @p at @s run tp @e[tag=clover_qa_cam] ~-2.458 ~1.387 ~3.517 -145.05 5.73");
      script.action("lab_fov_again", game, 8.1F, (mc, s) -> mc.options.fov().set(30));
      script.command("block_in_front", game, 8.2F, "execute as @p at @s run setblock ~-2 ~ ~2 minecraft:stone");
      script.capture("outline_on_behind_block", game, 9.2F);
      script.check("outline_still_on", game, 9.4F, mc -> !CharacterRenderer.stats().outlineOff());
      script.check("nothing_failed_open", game, 9.4F, mc -> CharacterRenderer.stats().failures() == 0);
      script.action("log_end", game, 9.5F, (mc, s) -> s.log("end: " + CharacterRenderer.stats()));
      script.action("restore", game, 9.7F, (mc, s) -> {
         mc.options.fov().set(this.savedFov);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CharacterRenderMode.set(this.savedMode);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.command("remove_block", game, 9.8F, "execute as @p at @s run setblock ~-2 ~ ~2 minecraft:air");
      script.command("remove_camera", game, 9.8F, "kill @e[tag=clover_qa_cam]");
      script.command("reset_look", game, 9.9F, "clover appearance reset @a");
      script.done(game, 10.6F);
   }

   private static void hideHud(Minecraft mc) {
      if (!mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }
   }

   private static void useCameraStand(Minecraft mc, ClientAudit.Script s) {
      List<ArmorStand> stands = mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(8.0), ArmorStand::isMarker);
      if (stands.isEmpty()) {
         s.fail("camera stand not found");
      } else {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity((Entity)stands.get(0));
      }
   }
}
