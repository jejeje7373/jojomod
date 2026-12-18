package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

public final class GrimoireSprintClearanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 964;
   private static final int Z = 964;
   private static final int PHASES = 8;
   private static final String HEADER = "trial,tick,clip,phase,bodyYaw,lookYaw,cameraYaw,cameraPitch,sprinting,travel,bookX,bookY,bookZ,gap,projected,obscured,capture\n";
   private final StringBuilder rows = new StringBuilder(
      "trial,tick,clip,phase,bodyYaw,lookYaw,cameraYaw,cameraPitch,sprinting,travel,bookX,bookY,bookZ,gap,projected,obscured,capture\n"
   );
   private final AtomicInteger pending = new AtomicInteger();
   private final boolean[] shots = new boolean[8];
   private ClientAudit.Script script;
   private GrimoireSprintClearanceScenario.Travel travel;
   private Matrix4f head;
   private CloverBookInk.Mesh mesh;
   private CloverBookFloatRenderer.MotionSample book;
   private String clip;
   private double phase;
   private double tick;
   private double lastPhase;
   private double minGap;
   private double maxProjection;
   private double maxObscured;
   private float bodyYaw;
   private float startLook;
   private int cycles;
   private int samples;
   private int sprints;
   private int countShots;
   private boolean enabled;
   private boolean holding;
   private boolean measuring;
   private boolean savedBattle;
   private Vec3 home;
   private Vec3 start;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private GameType mode;
   private CameraType camera;
   private ItemStack heldItem;
   private CloverPlayerGrimoire books;
   private double mana;
   private int food;
   private boolean flying;

   @Override
   public String description() {
      return "Head and drawn grimoire over real forward-left battle sprint cycles in the ordinary moving camera";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      HageQa.allPages(s);
      s.waitFor("live_player_in_reused_world", ClientAudit.AnyScreen.class, 0.0F, 12.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen);
         }
      });
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.command("clear_weather", GAME, 0.2F, "weather clear");
      s.action("prepare_magna_player", GAME, 0.2F, this::stage);
      s.waitFor("bound_book_on_ground", GAME, 0.0F, 12.0F, mc -> mc.player.onGround() && CloverPlayerGrimoire.is(mc.player, "magna"));
      s.action("open_battle_book_on_bound_key", GAME, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor(
         "authoritative_open_battle_book",
         GAME,
         0.2F,
         8.0F,
         mc -> BattleMode.bookBar()
            && CloverMeleeCombo.bookBattle(mc.player)
            && this.book != null
            && this.book.drawWeight() >= 0.999
            && this.book.openDegrees() > 45.0
            && !this.book.firstPerson()
      );

      for (boolean sprint : new boolean[]{true, false}) {
         this.run(s, new GrimoireSprintClearanceScenario.Travel("wa", true, true, false, sprint));
         this.run(s, new GrimoireSprintClearanceScenario.Travel("w", true, false, false, sprint));
         this.run(s, new GrimoireSprintClearanceScenario.Travel("a", false, true, false, sprint));
         this.run(s, new GrimoireSprintClearanceScenario.Travel("wd", true, false, true, sprint));
      }

      s.action("look_while_holding_wa", GAME, 0.0F, (mc, audit) -> {
         this.travel = new GrimoireSprintClearanceScenario.Travel("wa", true, true, false, true);
         this.holding = true;
         this.startLook = mc.gameRenderer.mainCamera().yRot();
         mc.player.setYRot(mc.player.getYRot() + 32.0F);
         mc.player.setXRot(mc.player.getXRot() - 12.0F);
      });
      s.waitFor(
         "ordinary_camera_follows_player_look",
         GAME,
         0.1F,
         6.0F,
         mc -> mc.getCameraEntity() == mc.player
            && Math.abs(Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - this.startLook)) > 25.0F
            && mc.options.keyUp.isDown()
            && mc.options.keyLeft.isDown()
      );
      s.action("cast_fireball_with_wa_held", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, "magna_exploding_fireball"));
      s.waitFor(
         "real_page_opens_while_moving",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return cast != null
               && "magna_exploding_fireball".equals(cast.moveId())
               && BattleMode.bookBar()
               && this.book != null
               && this.book.bookId().equals("magna")
               && mc.options.keyLeft.isDown();
         }
      );
      s.capture("wa_cast_ready", GAME, 0.0F);
      s.action("release_inputs", GAME, 0.0F, (mc, a) -> {
         this.holding = false;
         this.keys(mc);
      });
      s.waitFor("phase_captures_written", GAME, 0.0F, 15.0F, mc -> this.pending.get() == 0);
      s.action("write_samples_and_restore", GAME, 0.0F, this::restore);
      s.done(GAME, 0.2F);
   }

   private void run(ClientAudit.Script s, GrimoireSprintClearanceScenario.Travel trial) {
      String label = trial.name();
      s.action(label + "_restage", GAME, 0.0F, (mc, a) -> {
         this.holding = this.measuring = false;
         this.keys(mc);
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
            p.setDeltaMovement(Vec3.ZERO);
            p.setSprinting(false);
            return p.teleportTo(level, 964.5, y, 964.5, Set.of(), 0.0F, 8.0F, true);
         });
      });
      s.waitFor(
         label + "_ready",
         GAME,
         0.15F,
         6.0F,
         mc -> mc.player.onGround() && mc.player.position().subtract(new Vec3(964.5, mc.player.getY(), 964.5)).horizontalDistance() < 0.15
      );
      s.action(label + "_hold_keys", GAME, 0.0F, (mc, a) -> {
         this.travel = trial;
         this.holding = true;
         this.keys(mc);
         this.start = mc.player.position();
      });
      s.waitFor(
         label + "_full_stride",
         GAME,
         0.6F,
         6.0F,
         mc -> mc.player.position().distanceTo(this.start) > 1.0 && (!trial.forward || mc.player.isSprinting() == trial.sprint)
      );
      s.action(label + "_observe", GAME, 0.0F, (mc, a) -> {
         this.samples = this.cycles = this.sprints = this.countShots = 0;
         this.lastPhase = -1.0;
         this.minGap = Double.POSITIVE_INFINITY;
         this.maxProjection = this.maxObscured = 0.0;
         Arrays.fill(this.shots, false);
         this.measuring = true;
      });
      s.waitFor(label + "_three_cycles", GAME, 0.0F, 18.0F, mc -> this.cycles >= 3 && this.samples >= 20 && this.countShots >= (trial.primary() ? 8 : 1));
      s.action(
         label + "_check",
         GAME,
         0.0F,
         (mc, a) -> {
            this.measuring = this.holding = false;
            this.keys(mc);
            String metrics = String.format(
               Locale.ROOT,
               "%s frames=%d cycles=%d sprintFrames=%d travel=%.3f gap=%.5f projection=%.4f occlusion=%.4f captures=%d",
               label,
               this.samples,
               this.cycles,
               this.sprints,
               mc.player.position().distanceTo(this.start),
               this.minGap,
               this.maxProjection,
               this.maxObscured,
               this.countShots
            );
            HageQa.result(
               a,
               label + "_measured_rendered_head_and_book",
               this.samples >= 20
                  && this.cycles >= 3
                  && mc.getCameraEntity() == mc.player
                  && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
                  && (!trial.forward || (trial.sprint ? this.sprints == this.samples : this.sprints == 0)),
               metrics
            );
            HageQa.result(a, label + "_head_clear", this.minGap >= -0.001, metrics);
            if (trial.primary()) {
               HageQa.result(a, label + "_clearance_margin", this.minGap >= 0.02, metrics);
               HageQa.result(a, label + "_head_visible", this.maxObscured <= 0.01, metrics);
            }
         }
      );
   }

   private void stage(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.savedBattle = BattleMode.on();
      this.camera = mc.options.getCameraType();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mode = p.gameMode();
         this.books = CloverPlayerGrimoire.of(p);
         this.mana = CloverMana.current(p);
         this.heldItem = p.getMainHandItem().copy();
         this.flying = p.getAbilities().flying;
         this.food = p.getFoodData().getFoodLevel();
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.getFoodData().setFoodLevel(20);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         CloverMana.fill(p);
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
         return p.teleportTo(level, 964.5, y, 964.5, Set.of(), 0.0F, 8.0F, true);
      });
      this.enabled = true;
      NeoForge.EVENT_BUS.addListener(event -> {
         if (this.enabled && this.holding) {
            this.keys(mc);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         this.head = null;
         this.mesh = null;
         this.clip = null;
      });
      CloverBookFloatRenderer.observeHead((id, matrix) -> {
         if (id == mc.player.getId()) {
            this.head = new Matrix4f(matrix);
         }
      });
      CloverBookFloatRenderer.observePageMesh((id, value) -> {
         if (id == mc.player.getId()) {
            this.mesh = value;
         }
      });
      CloverBookFloatRenderer.observeMotion(value -> {
         if (value.entityId() == mc.player.getId()) {
            this.book = value;
         }
      });
      CharacterRenderer.observeSwordDraws((at, facing, id, pose, partial) -> {
         if (this.measuring && pose != null && id != null && id.contains("loop")) {
            ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.observedGait(mc.player, at);
            if (gait != null && id.equals(gait.clipId())) {
               double normalized = gait.seconds() / ComboOneMotion.locomotionDuration(id);
               this.phase = normalized - Math.floor(normalized);
               this.tick = at;
               this.clip = id;
               this.bodyYaw = facing;
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> this.frame(mc));
   }

   private void keys(Minecraft mc) {
      mc.options.keyUp.setDown(this.holding && this.travel.forward);
      mc.options.keyLeft.setDown(this.holding && this.travel.left);
      mc.options.keyRight.setDown(this.holding && this.travel.right);
      mc.options.keySprint.setDown(this.holding && this.travel.sprint);
   }

   private void frame(Minecraft mc) {
      if (this.measuring && this.head != null && this.mesh != null && this.clip != null && this.book != null && !(this.book.drawWeight() < 0.999)) {
         if (this.lastPhase - this.phase > 0.5) {
            this.cycles++;
         }

         this.lastPhase = this.phase;
         this.samples++;
         if (mc.player.isSprinting()) {
            this.sprints++;
         }

         Camera camera = mc.gameRenderer.mainCamera();
         double gap = GrimoireHeadContact.clearance(this.head, this.mesh);
         GrimoireHeadProjection.Sample projection = GrimoireHeadProjection.sample(this.head, this.mesh, camera.rotation());
         this.minGap = Math.min(this.minGap, gap);
         this.maxProjection = Math.max(this.maxProjection, projection.overlap());
         this.maxObscured = Math.max(this.maxObscured, projection.obscured());
         int nearest = (int)Math.round(this.phase * 8.0) % 8;
         double error = Math.abs(this.phase - nearest / 8.0);
         String shot = "";
         if (Math.min(error, 1.0 - error) <= 0.035 && !this.shots[nearest] && (this.travel.primary() || nearest == 2)) {
            this.shots[nearest] = true;
            this.countShots++;
            shot = this.travel.name() + "_phase_" + nearest;
            this.pending.incrementAndGet();
            Screenshot.grab(this.script.output().toFile(), shot + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> this.pending.decrementAndGet());
         }

         Vec3 offset = this.book.book().subtract(this.book.feet());
         this.rows
            .append(
               String.format(
                  Locale.ROOT,
                  "%s,%.4f,%s,%.5f,%.2f,%.2f,%.2f,%.2f,%b,%.4f,%.5f,%.5f,%.5f,%.6f,%.5f,%.5f,%s%n",
                  this.travel.name(),
                  this.tick,
                  this.clip,
                  this.phase,
                  this.bodyYaw,
                  mc.player.getYRot(),
                  camera.yRot(),
                  camera.xRot(),
                  mc.player.isSprinting(),
                  mc.player.position().distanceTo(this.start),
                  offset.x,
                  offset.y,
                  offset.z,
                  gap,
                  projection.overlap(),
                  projection.obscured(),
                  shot
               )
            );
      }
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.enabled = this.holding = this.measuring = false;
      this.keys(mc);
      Files.writeString(a.output().resolve("grimoire-strides.csv"), this.rows);
      CharacterRenderer.observeSwordDraws(null);
      CloverBookFloatRenderer.observeMotion(null);
      CloverBookFloatRenderer.observeHead(null);
      CloverBookFloatRenderer.observePageMesh(null);
      if (BattleMode.on() != this.savedBattle) {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      }

      mc.options.setCameraType(this.camera);
      HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.heldItem);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         p.getFoodData().setFoodLevel(this.food);
         CloverMana.set(p, this.mana);
         return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
   }

   private record Travel(String keys, boolean forward, boolean left, boolean right, boolean sprint) {
      String name() {
         return this.keys + (this.sprint ? "_sprint" : "_walk");
      }

      boolean primary() {
         return this.forward && this.left && this.sprint;
      }
   }
}
