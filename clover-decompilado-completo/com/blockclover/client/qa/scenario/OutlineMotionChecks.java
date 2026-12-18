package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;

final class OutlineMotionChecks {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int FRAMES = 5;
   private final AtomicInteger pending = new AtomicInteger();
   private ClientAudit.Script audit;
   private CloverPlayerGrimoire savedBook;
   private GameType savedMode;
   private boolean toggleSprint;
   private boolean battle;
   private double feetError;
   private int feetSamples;
   private CompletableFuture<Integer> swimMinimum;
   private ItemStack savedChest;
   private UnrealSwordScenario.SavedPlayer savedSword;
   private String movement = "";
   private String recording;
   private int frame;
   private boolean packScene;
   private boolean packLine;
   private int preCompositeFrames;
   private int finishAt;
   private long started;
   private long passes;
   private long draws;

   void append(ClientAudit.Script script) {
      this.audit = script;
      HageQa.allPages(script);
      script.action("stage_motion", GAME, 0.0F, (mc, s) -> {
         this.battle = BattleMode.on();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         this.toggleSprint = (Boolean)mc.options.toggleSprint().get();
         mc.options.toggleSprint().set(false);
         HageQa.onServer(mc, p -> {
            this.savedBook = CloverPlayerGrimoire.of(p);
            this.savedMode = p.gameMode();
            this.savedChest = p.getItemBySlot(EquipmentSlot.CHEST).copy();
            p.setGameMode(GameType.SURVIVAL);
            p.getFoodData().setFoodLevel(20);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("yuno"));
            CloverMana.fill(p);
            return null;
         });
         CharacterRenderer.observeAvatarDraws((id, tick, yaw, clip, pose, partial, feet) -> {
            if (this.recording != null && mc.player.getId() == id && !mc.player.isPassenger()) {
               this.feetSamples++;
               this.feetError = Math.max(this.feetError, feet.distanceTo(mc.player.getPosition(partial)));
            }
         });
         NeoForge.EVENT_BUS.addListener(this::input);
      });
      script.command("motion_clear_path", GAME, 0.0F, "execute as @p at @s run fill ~-20 ~-1 ~-20 ~20 ~-1 ~20 minecraft:grass_block");
      script.command("motion_remove_props", GAME, 0.0F, "kill @e[tag=clover_qa_figure]");
      this.shot(script, "stand", mc -> mc.player.onGround());
      this.shot(script, "sprint", mc -> mc.player.isSprinting() && mc.player.getDeltaMovement().horizontalDistance() > 0.09);
      this.shot(script, "turn", mc -> mc.player.isSprinting());
      script.command("light_costume", GAME, 0.0F, "execute as @p run clover appearance set outfit mimosa_golden_dawn");
      script.command("blonde_hair", GAME, 0.0F, "execute as @p run clover appearance set hairColor blonde");
      script.waitFor("light_costume_visible", GAME, 0.0F, 12.0F, mc -> lookReady(mc, "mimosa_golden_dawn"));
      this.shot(script, "strafe", mc -> mc.player.getDeltaMovement().horizontalDistance() > 0.04);
      this.shot(script, "jump", mc -> !mc.player.onGround());
      this.shot(script, "spin", mc -> true);
      script.command("night_colours", GAME, 0.0F, "time set midnight");
      script.command("colour_costume", GAME, 0.0F, "execute as @p run clover appearance set outfit jack_red_cloak");
      script.waitFor("red_costume_visible", GAME, 0.0F, 12.0F, mc -> lookReady(mc, "jack_red_cloak"));
      this.shot(script, "crouch", mc -> mc.player.isCrouching());
      script.action("motion_disable_outline", GAME, 0.0F, (mc, s) -> {
         CloverClientConfig.previewCharacterOutline(false);
         this.passes = CharacterRenderer.stats().outlinePasses();
         this.draws = CharacterRenderer.stats().batchedDepthDraws();
      });
      this.shot(script, "off", mc -> true);
      script.check(
         "disabled_skips_lines_and_depth",
         GAME,
         0.0F,
         mc -> CharacterRenderer.stats().outlinePasses() == this.passes && CharacterRenderer.stats().batchedDepthDraws() == this.draws
      );
      script.action("motion_restore_outline", GAME, 0.0F, (mc, s) -> CloverClientConfig.previewCharacterOutline(true));
      script.action("motion_cast_page", GAME, 0.0F, (mc, s) -> HageQa.castPage(mc, CloverGrimoires.book("yuno").moves().getFirst().id()));
      this.shot(script, "cast", mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) != null);
      script.check(
         "reenabled_resumes_depth_and_lines",
         GAME,
         0.0F,
         mc -> CharacterRenderer.stats().outlinePasses() > this.passes && CharacterRenderer.stats().batchedDepthDraws() > this.draws
      );
      script.waitFor("spell_complete", GAME, 0.0F, 12.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.command("cold_light", GAME, 0.0F, "execute as @p at @s run setblock ~1 ~ ~ minecraft:soul_lantern");
      this.shot(script, "torch", mc -> true);
      script.command("hurt_flash", GAME, 0.0F, "damage @p 1 minecraft:generic");
      this.shot(script, "hurt", mc -> mc.player.hurtTime > 0);
      script.command("remove_cold_light", GAME, 0.0F, "execute as @p at @s run setblock ~1 ~ ~ minecraft:air");
      script.command("sunrise_for_extended_poses", GAME, 0.0F, "time set noon");
      script.command("prepare_mount", GAME, 0.0F, "execute as @p at @s run summon minecraft:pig ~ ~ ~ {NoAI:1b,Silent:1b,Tags:[\"clover_outline_mount\"]}");
      script.command("mount", GAME, 0.0F, "ride @p mount @e[tag=clover_outline_mount,limit=1]");
      this.shot(script, "mounted", mc -> mc.player.isPassenger());
      script.command("dismount", GAME, 0.0F, "ride @p dismount");
      script.command("remove_mount", GAME, 0.0F, "kill @e[tag=clover_outline_mount]");
      script.command("fill_swim_lane", GAME, 0.0F, "fill 1240 -60 -1205 1245 -58 -1170 minecraft:water");
      script.command("enter_water", GAME, 0.0F, "tp @p 1242.5 -59.5 -1204.5 0 0");
      this.shot(script, "swim", mc -> mc.player.isSwimming());
      script.action(
         "measure_submerged_outline",
         GAME,
         0.0F,
         (mc, s) -> this.swimMinimum = CompletableFuture.supplyAsync(() -> minimumSwimPixels(s.output().resolve("screenshots")))
      );
      script.waitFor("submerged_frames_read", GAME, 0.0F, 45.0F, mc -> this.swimMinimum.isDone());
      script.action("submerged_line_survives_water", GAME, 0.0F, (mc, s) -> {
         int count = this.swimMinimum.join();
         HageQa.result(s, "submerged_line_survives_water", count >= 100, count + " changed actor-region pixels in the weakest frame");
      });
      script.action("stage_glide", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
         p.teleportTo(p.level(), 1205.5, -38.0, -1186.5, Set.of(), 0.0F, 12.0F, true);
         p.startFallFlying();
         return null;
      }));
      this.shot(script, "glide", mc -> mc.player.isFallFlying());
      script.command("clear_water", GAME, 0.0F, "fill 1240 -60 -1205 1245 -58 -1170 minecraft:air");
      script.action("stage_asta_mode", GAME, 0.0F, (mc, s) -> UnrealSwordScenario.equipAtQaSite(mc, saved -> this.savedSword = saved));
      this.shot(script, "asta_sword", mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround());
      script.action("sheathe_asta", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverModeService.keyToggle(p);
         return null;
      }));
      UnrealSwordScenario.restoreHand(script, () -> this.savedSword);
      script.action(
         "restore_motion_stage",
         GAME,
         0.0F,
         (mc, s) -> {
            if (BattleMode.on() != this.battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            CharacterRenderer.observeAvatarDraws(null);
            HageQa.result(
               s,
               "submitted_feet_match_interpolation",
               this.feetSamples > 0 && this.feetError < 0.002,
               this.feetSamples + " player draws, maximum feet error " + this.feetError + " blocks"
            );
            s.log("Pack pre-composite frames captured " + this.preCompositeFrames);
            this.movement = "";
            setKeys(mc, "");
            mc.options.toggleSprint().set(this.toggleSprint);
            CloverClientConfig.clearCharacterOutlinePreview();
            HageQa.onServer(mc, p -> {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBook);
               p.setItemSlot(EquipmentSlot.CHEST, this.savedChest);
               p.setGameMode(this.savedMode);
               return null;
            });
         }
      );
   }

   private static int minimumSwimPixels(Path screenshots) {
      int minimum = Integer.MAX_VALUE;

      try {
         for (int index = 0; index < 5; index++) {
            String stem = String.format(Locale.ROOT, "motion_swim_%02d_", index);
            BufferedImage scene = ImageIO.read(screenshots.resolve(stem + "scene.png").toFile());
            BufferedImage line = ImageIO.read(screenshots.resolve(stem + "line.png").toFile());
            int width = scene.getWidth();
            int height = scene.getHeight();
            int count = 0;
            int left = width / 5;
            int right = 3 * width / 5;
            int[] source = new int[right - left];
            int[] result = new int[right - left];

            for (int y = height / 3; y < 4 * height / 5; y++) {
               scene.getRGB(left, y, source.length, 1, source, 0, source.length);
               line.getRGB(left, y, result.length, 1, result, 0, result.length);

               for (int x = 0; x < source.length; x++) {
                  int a = source[x];
                  int b = result[x];
                  if (Math.abs((a & 0xFF) - (b & 0xFF)) > 10
                     || Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) > 10
                     || Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) > 10) {
                     count++;
                  }
               }
            }

            minimum = Math.min(minimum, count);
         }

         return minimum;
      } catch (IOException var17) {
         throw new IllegalStateException("Unable to compare swimmer screenshots", var17);
      }
   }

   private static boolean lookReady(Minecraft mc, String outfit) {
      CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
      return outfit.equals(look.get("outfit")) && CharacterRenderer.isReady(look);
   }

   private void shot(ClientAudit.Script script, String name, Predicate<Minecraft> ready) {
      script.action("start_" + name, GAME, 0.0F, (mc, s) -> {
         this.movement = name;
         this.started = mc.level.getGameTime();
      });
      script.waitFor(
         "pose_" + name,
         GAME,
         0.0F,
         6.0F,
         mc -> mc.level.getGameTime() >= this.started + (!name.equals("cast") && !name.equals("hurt") ? 5 : 0)
            && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
            && ready.test(mc)
      );
      script.action(
         "record_" + name,
         GAME,
         0.0F,
         (mc, s) -> {
            this.startCapture(name, 5);
            s.log(
               "motion "
                  + name
                  + " "
                  + mc.player.position()
                  + " velocity "
                  + mc.player.getDeltaMovement()
                  + " yaw "
                  + mc.player.getYRot()
                  + " crouched "
                  + mc.player.isCrouching()
                  + " sprinting "
                  + mc.player.isSprinting()
                  + " game tick "
                  + mc.level.getGameTime()
            );
         }
      );
      script.waitFor("frames_" + name, GAME, 0.0F, 20.0F, mc -> this.recording == null && this.pending.get() == 0);
   }

   private void input(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.movement.isEmpty() && mc.player != null) {
         setKeys(mc, this.movement);
         if (this.movement.equals("spin") || this.movement.equals("turn")) {
            mc.player.setYRot(mc.player.getYRot() + (this.movement.equals("spin") ? 28 : 13));
         }
      }
   }

   private static void setKeys(Minecraft mc, String name) {
      boolean running = name.equals("sprint") || name.equals("turn") || name.equals("swim");
      mc.options.keyUp.setDown(running);
      mc.options.keySprint.setDown(running);
      mc.options.keyRight.setDown(name.equals("strafe"));
      mc.options.keyJump.setDown(name.equals("jump"));
      mc.options.keyShift.setDown(name.equals("crouch"));
   }

   void register(ClientAudit.Script script) {
      this.audit = script;
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::before);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::after);
   }

   void inkPair(ClientAudit.Script script, String name) {
      script.action("capture_" + name + "_scene_and_ink", GAME, 0.0F, (mc, s) -> this.startCapture(name, 1));
      script.waitFor(name + "_frame_written", GAME, 0.0F, 20.0F, mc -> this.recording == null && this.pending.get() == 0);
   }

   private void startCapture(String name, int count) {
      this.frame = 0;
      this.packScene = false;
      this.packLine = false;
      this.recording = name;
      this.finishAt = count;
      if (CharacterOutline.shaderPackInUse() && !name.equals("off")) {
         CharacterOutline.observePackPass(this::packStage);
      }
   }

   private void packStage(boolean inkDrawn, RenderTarget target) {
      if (this.recording != null) {
         if (inkDrawn) {
            if (!this.packScene || this.packLine) {
               this.audit.fail("Out of order pack ink capture in " + this.recording);
            }

            this.packLine = true;
         } else {
            if (this.packScene) {
               this.audit.fail("Duplicate pack scene capture in " + this.recording);
            }

            this.packScene = true;
         }

         this.capture(inkDrawn ? "line" : "scene", target);
      }
   }

   private void before(AfterLevel event) {
      if (this.recording != null && !this.packScene) {
         this.capture("scene", Minecraft.getInstance().gameRenderer.mainRenderTarget());
      }
   }

   private void after(AfterLevel event) {
      if (this.recording != null) {
         RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
         if (this.recording.startsWith("race_")) {
            try {
               Field field = CharacterOutline.class.getDeclaredField("frameRect");
               field.setAccessible(true);
               int[] rect = (int[])field.get(null);
               if (rect == null) {
                  this.audit.fail("No submitted outline bounds for " + this.recording);
               } else {
                  this.audit
                     .log(this.recording + " scissor (image x,y,w,h) " + rect[0] + "," + (main.height - rect[1] - rect[3]) + "," + rect[2] + "," + rect[3]);
               }
            } catch (ReflectiveOperationException var5) {
               throw new IllegalStateException("Could not inspect the outline scissor", var5);
            }
         }

         boolean pack = CharacterOutline.shaderPackInUse();
         if (!this.packLine) {
            this.capture("line", main);
         }

         if (pack) {
            this.capture("display", main);
            if (!this.recording.equals("off")
               && Boolean.parseBoolean(System.getenv("CLOVER_OUTLINE_QA_REQUIRE_PRECOMPOSITE"))
               && (!this.packScene || !this.packLine || !CharacterOutline.packPassPreComposite())) {
               this.audit.fail("Missing pre-composite pack ink during " + this.recording + " frame " + this.frame);
            }
         }

         if (this.packScene && this.packLine) {
            this.preCompositeFrames++;
         }

         this.packScene = false;
         this.packLine = false;
         if (++this.frame == this.finishAt) {
            this.recording = null;
            CharacterOutline.observePackPass(null);
         }
      }
   }

   private void capture(String phase, RenderTarget target) {
      String name = String.format(Locale.ROOT, "motion_%s_%02d_%s.png", this.recording, this.frame, phase);
      this.pending.incrementAndGet();
      Screenshot.grab(this.audit.output().toFile(), name, target, 1, message -> {
         if (!Files.isRegularFile(this.audit.output().resolve("screenshots").resolve(name))) {
            this.audit.fail("Missing motion frame " + name);
         }

         this.pending.decrementAndGet();
      });
   }
}
