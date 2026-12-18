package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.BoarDust;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.FighterKits;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.FighterBrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class BoarDustScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AT = new Vec3(700.5, -60.0, 700.5);
   private final List<Integer> ids = new ArrayList<>();
   private ClientAudit.Script script;
   private ArmorStand camera;
   private float t = 2.0F;
   private int ended;

   @Override
   public String description() {
      return "Boar rush dust: side, behind, as the target, matriarch, wall, grass and stone, day and night, a row at 26 blocks";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private void server(String name, float wait, BoarDustScenario.Server run) {
      this.t += wait;
      this.script.action(name, GAME, this.t, (mc, s) -> mc.getSingleplayerServer().execute(() -> {
         ServerPlayer player = (ServerPlayer)mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
         run.run(player.level(), player);
      }));
   }

   private void shot(String name, float wait) {
      this.t += wait;
      this.script.capture(name, GAME, this.t);
   }

   private void view(Minecraft mc, double ahead, double side, double up, double look) {
      Entity boar = mc.level.getEntity(this.ids.getFirst());
      Vec3 dir = Vec3.directionFromRotation(0.0F, boar.getYRot());
      Vec3 left = new Vec3(dir.z, 0.0, -dir.x);
      Vec3 eye = boar.position().add(dir.scale(ahead)).add(left.scale(side)).add(0.0, up, 0.0);
      Vec3 to = boar.position().add(dir.scale(look)).add(0.0, 0.8, 0.0).subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
      if (this.camera == null) {
         this.camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      this.camera.snapTo(eye.x, eye.y - this.camera.getEyeHeight(), eye.z, yaw, pitch);
      this.camera.setYHeadRot(yaw);
      this.camera.xRotO = pitch;
      this.camera.yRotO = yaw;
      this.camera.yHeadRotO = yaw;
      mc.setCameraEntity(this.camera);
   }

   private void reset(float wait) {
      this.server("clear", wait, (level, player) -> {
         level.getEntities((Entity)null, player.getBoundingBox().inflate(80.0, 30.0, 80.0), e -> e instanceof Mob).forEach(Entity::discard);
         player.teleportTo(level, AT.x, AT.y, AT.z, Set.of(), 0.0F, 4.0F, true);
         player.setDeltaMovement(Vec3.ZERO);
         player.setHealth(player.getMaxHealth());
         this.ids.clear();
      });
      this.script.action("own_view", GAME, this.t, (mc, s) -> mc.setCameraEntity(mc.player));
      this.t += 0.6F;
   }

   private void charge(String name, String kit, double ahead, double side, double up, double look, int frames, boolean firstPerson) {
      this.reset(0.2F);
      this.server(name + "_spawn", 0.1F, (level, player) -> {
         CloverBeast beast = CloverNpcs.spawnBeast(level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), AT.add(0.0, 0.0, 9.5), 180.0F, true);
         FighterKits.attach(beast, kit, 3, player.getUUID());
         this.ids.add(beast.getId());
      });
      this.t += 0.3F;
      this.script.waitFor(name + "_rushes", GAME, this.t, 45.0F, mc -> !this.ids.isEmpty() && BoarDust.rushing(this.ids.getFirst()));
      this.t = 0.0F;
      this.script.action(name + "_view", GAME, this.t, (mc, s) -> {
         this.ended = BoarDust.thrown(2) + BoarDust.thrown(3);
         s.log(name + " begins: " + BoarDust.stats());
         if (!firstPerson) {
            this.view(mc, ahead, side, up, look);
         }
      });

      for (int i = 0; i < frames; i++) {
         this.shot(name + "_run" + i, i == 0 ? 0.3F : 0.15F);
      }

      this.script.action(name + "_cost", GAME, this.t, (mc, s) -> s.log(name + " running: " + BoarDust.stats() + " fps " + mc.getFps()));
      this.script.waitFor(name + "_ends", GAME, this.t, 6.0F, mc -> BoarDust.thrown(2) + BoarDust.thrown(3) > this.ended);
      this.t = 0.0F;
      this.shot(name + "_end0", 0.2F);
      this.shot(name + "_end1", 0.35F);
      this.script.action(name + "_log", GAME, this.t, (mc, s) -> s.log(name + " ended: " + BoarDust.stats()));
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 1.0F, (mc, x) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });

      for (String command : List.of(
         "gamerule spawn_mobs false",
         "weather clear",
         "time set noon",
         "gamerule advance_time false",
         "difficulty normal",
         "fill 670 -60 670 730 -50 740 air",
         "fill 670 -61 670 730 -61 740 grass_block"
      )) {
         s.command(command, GAME, 1.0F, command);
      }

      s.action(
         "camera",
         GAME,
         1.0F,
         (mc, x) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.getSingleplayerServer()
               .execute(() -> ((ServerPlayer)mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst()).setGameMode(GameType.SURVIVAL));
         }
      );
      this.reset(0.0F);
      this.server("jog_spawn", 0.1F, (level, player) -> {
         CloverBeast beast = CloverNpcs.spawnBeast(level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), AT.add(6.0, 0.0, 12.0), 180.0F, true);
         beast.setBrain(new BoarDustScenario.Runner(beast, false, 0.38));
         this.ids.add(beast.getId());
      });
      this.t += 3.6F;
      s.action("jog_none", GAME, this.t, (mc, x) -> HageQa.result(x, "fast_run_raises_no_dust", BoarDust.thrown(0) == 0, BoarDust.stats()));
      this.reset(0.2F);
      this.server("lunge_spawn", 0.1F, (level, player) -> {
         CloverBeast beast = CloverNpcs.spawnBeast(level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), AT.add(-6.0, 0.0, 26.0), 180.0F, true);
         FighterKits.attach(beast, "boar_matriarch", 3, player.getUUID());
         beast.setBrain(new BoarDustScenario.Runner(beast, false, 0.9));
         this.ids.add(beast.getId());
      });
      this.t += 0.3F;
      s.waitFor("lunge_rushes", GAME, this.t, 8.0F, mc -> !this.ids.isEmpty() && BoarDust.rushing(this.ids.getFirst()));
      this.t = 0.0F;
      s.action("lunge_view", GAME, this.t, (mc, x) -> this.view(mc, 9.0, 8.0, 2.2, 7.0));
      this.shot("lunge_run0", 0.35F);
      this.shot("lunge_run1", 0.3F);
      s.action("lunge_some", GAME, this.t, (mc, x) -> HageQa.result(x, "lunge_raises_dust", BoarDust.thrown(0) >= 8, BoarDust.stats()));
      this.charge("side_day", "boar", 4.5, 7.5, 1.6, 4.5, 6, false);
      this.charge("above_day", "boar", -5.0, 0.8, 6.5, 3.0, 3, false);
      this.charge("behind_day", "boar", -7.0, 1.5, 3.2, 4.0, 3, false);
      this.charge("target_day", "boar", 0.0, 0.0, 0.0, 0.0, 3, true);
      this.charge("matriarch_day", "boar_matriarch", 9.0, 7.0, 2.2, 3.0, 4, false);
      s.command("stone", GAME, this.t + 0.2F, "fill 690 -61 690 711 -61 716 stone");
      s.command("wall", GAME, this.t + 0.2F, "fill 694 -60 698 707 -56 698 stone_bricks");
      this.t += 0.3F;
      this.charge("wall_day", "boar", 6.0, 7.0, 1.8, 6.0, 3, false);
      s.command("night", GAME, this.t + 0.2F, "time set midnight");
      this.t += 0.6F;
      this.charge("wall_night", "boar", 6.0, 7.0, 1.8, 6.0, 2, false);
      s.command("wall_off", GAME, this.t + 0.2F, "fill 694 -60 698 707 -56 698 air");
      s.command("grass", GAME, this.t + 0.2F, "fill 690 -61 690 711 -61 716 grass_block");
      this.t += 0.3F;
      this.charge("side_night", "boar", 4.5, 7.5, 1.6, 4.5, 3, false);
      s.command("noon", GAME, this.t + 0.2F, "time set noon");
      s.command("dirt", GAME, this.t + 0.2F, "fill 690 -61 690 711 -61 716 dirt");
      this.t += 0.6F;
      this.charge("side_dirt", "boar", 4.5, 7.5, 1.6, 4.5, 3, false);
      s.command("grass_again", GAME, this.t + 0.2F, "fill 690 -61 690 711 -61 716 grass_block");
      this.reset(0.4F);
      this.server(
         "row_spawn",
         0.1F,
         (level, player) -> {
            for (int i = 0; i < 10; i++) {
               CloverBeast beast = CloverNpcs.spawnBeast(
                  level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), AT.add(-8.0 + i * 2.2, 0.0, 32 - i % 3), 180.0F, true
               );
               beast.setBrain(new BoarDustScenario.Runner(beast, true, 0.42));
               this.ids.add(beast.getId());
            }
         }
      );
      this.t += 0.3F;
      s.action("row_before", GAME, this.t, (mc, x) -> x.log("row before: " + BoarDust.stats() + " fps " + mc.getFps()));
      s.waitFor("row_rushes", GAME, this.t, 8.0F, mc -> !this.ids.isEmpty() && BoarDust.rushing(this.ids.getFirst()));
      this.t = 0.0F;
      s.action("row_view", GAME, this.t, (mc, x) -> this.view(mc, 5.0, 26.0, 3.0, 5.0));
      this.shot("row_run0", 0.5F);
      s.action("row_cost", GAME, this.t, (mc, x) -> x.log("row running: " + BoarDust.stats() + " fps " + mc.getFps()));
      this.shot("row_run1", 0.6F);
      this.shot("row_end", 0.8F);
      s.action("row_log", GAME, this.t, (mc, x) -> x.log("row ended: " + BoarDust.stats() + " fps " + mc.getFps()));
      this.t += 0.2F;
      s.action(
         "totals",
         GAME,
         this.t,
         (mc, x) -> {
            HageQa.result(
               x,
               "trail_scrape_skid_crash_all_thrown",
               BoarDust.thrown(0) > 40 && BoarDust.thrown(1) > 6 && BoarDust.thrown(2) > 6 && BoarDust.thrown(3) >= 2,
               BoarDust.stats()
            );
            HageQa.result(x, "drawing_did_not_fail", !BoarDust.failed(), BoarDust.stats());
            mc.setCameraEntity(mc.player);
         }
      );
      this.reset(0.2F);
      this.server("tidy", 0.5F, (level, player) -> player.setGameMode(GameType.CREATIVE));
      s.command("time", GAME, this.t + 0.1F, "gamerule advance_time true");
      s.done(GAME, this.t + 1.0F);
   }

   private static final class Runner implements FighterBrain {
      private final CloverBeast beast;
      private final boolean windup;
      private final double speed;
      private int n;

      Runner(CloverBeast beast, boolean windup, double speed) {
         this.beast = beast;
         this.windup = windup;
         this.speed = speed;
      }

      @Override
      public void tick() {
         this.n++;
         if (this.windup && this.n == 1) {
            this.beast.playAction("charge", false);
         }

         if (this.n == 30) {
            this.beast.stopAction();
         }

         Vec3 step = this.n >= 30 && this.n < 62 ? Vec3.directionFromRotation(0.0F, this.beast.getYRot()).scale(this.speed) : Vec3.ZERO;
         this.beast.setDeltaMovement(step.x, this.beast.getDeltaMovement().y, step.z);
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }

   private interface Server {
      void run(ServerLevel var1, ServerPlayer var2);
   }
}
