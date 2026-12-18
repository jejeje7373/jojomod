package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.network.MarsDefensePayload;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

public final class MarsHarpeDodgeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String HARPE = "mars_harpe";
   private static final int SITE = 1488;
   private static final double SPREAD = 0.02;
   private static final double RECORD_TICKS = 13.0;
   private static final Object[][] DIRS = new Object[][]{
      {"right", 1, 0},
      {"front_right", 1, 1},
      {"front", 0, 1},
      {"front_left", -1, 1},
      {"left", -1, 0},
      {"back_left", -1, -1},
      {"back", 0, -1},
      {"back_right", 1, -1}
   };
   private static boolean listening;
   private static MarsHarpeDodgeScenario live;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<double[]> rows = new ArrayList<>();
   private Vec3 home;
   private Vec3 origin;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private CameraType oldView;
   private long pressed;
   private long start = -1L;
   private long before;
   private long lastFrame = -1L;
   private double frameTicks;
   private boolean recording;
   private ArmorStand observer;
   private Vec3 eyeAt;
   private Vec3 lookAt;

   @Override
   public String description() {
      return "Harpe: the forming halo follows the drawn body smoothly through a dodge in all eight directions";
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame();
            }
         });
      }

      CloverMarsWorldVisuals.observeHarpePivot((owner, now, x, y, z) -> {
         if (live != null) {
            live.pivot(owner, now, x, z);
         }
      });
      live = this;
      HageQa.allPages(s);
      s.waitFor("load_saved_player", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action("equip_mars_on_open_ground", GAME, 0.3F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         Item item = (Item)BuiltInRegistries.ITEM.getValue(BlockClover.id("mars_grimoire"));
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeLevel = p.level();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.mode = p.gameMode();
            Inventory inventory = p.getInventory();

            for (int i = 0; i < inventory.getContainerSize(); i++) {
               this.savedSlots.add(inventory.getItem(i).copy());
            }

            p.setGameMode(GameType.SURVIVAL);
            inventory.clearContent();
            inventory.setSelectedSlot(0);
            inventory.setItem(0, new ItemStack(item));
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            CloverMana.fill(p);
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(93, 93).getHeight(Types.MOTION_BLOCKING, 1488, 1488) + 1;
            this.origin = new Vec3(1488.5, y, 1488.5);
            p.teleportTo(level, this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "book_equipped", GAME, 0.2F, 12.0F, mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars")
      );
      HageQa.drawBook(s, "mars_book", "mars");

      for (int c = 0; c < DIRS.length / 2; c++) {
         String cast = "cast" + c;
         s.action(cast + "_stage", GAME, 0.3F, (mc, a) -> {
            this.start = -1L;
            HageQa.onServer(mc, p -> {
               CloverMana.fill(p);
               p.setDeltaMovement(Vec3.ZERO);
               p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
               return null;
            });
            mc.player.setYRot(0.0F);
            mc.player.setXRot(10.0F);
         });
         s.waitFor(cast + "_settled", GAME, 0.5F, 6.0F, mc -> mc.player.onGround() && mc.player.position().distanceTo(this.origin) < 0.1);
         s.waitFor(cast + "_cooldown", GAME, 0.0F, 8.0F, mc -> CloverMarsKit.cooldownLeft(mc.player, "mars_harpe", 0.0F) <= 0.0F);
         s.action(cast + "_key", GAME, 0.0F, (mc, a) -> {
            this.pressed = mc.level.getGameTime();
            HageQa.castPage(mc, "mars_harpe");
         });
         s.waitFor(cast + "_cast", GAME, 0.0F, 9.0F, mc -> {
            CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), "mars_harpe");
            if (event != null && event.start() >= this.pressed - 5L) {
               this.start = event.start();
               return true;
            } else {
               return false;
            }
         });
         this.dodge(s, 2 * c, 3);
         this.dodge(s, 2 * c + 1, 30);
         s.waitFor(
            cast + "_over", GAME, 0.0F, 8.0F, mc -> this.start >= 0L && mc.level.getGameTime() - this.start >= CloverMarsKit.page("mars_harpe").beat("end") + 2
         );
      }

      s.action(
         "harpe_dodge_report",
         GAME,
         0.0F,
         (mc, a) -> Files.writeString(a.output().resolve("mars-harpe-dodge.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report))
      );
      s.action("restore_player", GAME, 0.0F, (mc, a) -> {
         this.recording = false;
         this.observer = null;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         live = null;
         CloverMarsWorldVisuals.observeHarpePivot(null);
         HageQa.onServer(mc, p -> {
            Inventory inventory = p.getInventory();
            inventory.clearContent();

            for (int i = 0; i < this.savedSlots.size(); i++) {
               inventory.setItem(i, this.savedSlots.get(i));
            }

            p.setGameMode(this.mode);
            p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void dodge(ClientAudit.Script s, int i, int age) {
      String name = (String)DIRS[i][0];
      int strafe = (Integer)DIRS[i][1];
      int forward = (Integer)DIRS[i][2];
      s.waitFor(name + "_cast_age", GAME, 0.0F, 4.0F, mc -> this.start >= 0L && mc.level.getGameTime() - this.start >= age);
      s.action(name + "_press", GAME, 0.0F, (mc, a) -> {
         if (i == 3) {
            Vec3 at = mc.player.position();
            this.eyeAt = at.add(CloverMarsGeometry.world(Vec3.ZERO, 0.0F, new Vec3(-5.0, 1.6, 1.0)));
            this.lookAt = at.add(CloverMarsGeometry.world(Vec3.ZERO, 0.0F, new Vec3(0.0, 1.1, -1.0)));
            this.observer = new ArmorStand(mc.level, this.eyeAt.x, this.eyeAt.y, this.eyeAt.z);
            this.place();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(this.observer);
         }

         this.rows.clear();
         this.lastFrame = -1L;
         this.recording = true;
         CloverDodgePayload last = ClientDodge.accepted(mc.player);
         this.before = last == null ? Long.MIN_VALUE : last.startTick();
         ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, strafe, forward), new CustomPacketPayload[0]);
      });
      s.waitFor(name + "_accepted", GAME, 0.0F, 3.0F, mc -> {
         CloverDodgePayload d = ClientDodge.accepted(mc.player);
         return d != null && d.startTick() > this.before;
      });
      if (i == 1 || i == 3) {
         s.waitFor(name + "_mid_dodge", GAME, 0.0F, 3.0F, mc -> {
            double a = dodgeAge(mc);
            return a >= 1.5 && a <= 3.5;
         });
         s.capture("harpe_dodge_" + name + (i == 1 ? "_third" : "_side"), GAME, 0.0F);
      }

      s.waitFor(name + "_dodge_done", GAME, 0.0F, 4.0F, mc -> dodgeAge(mc) >= 13.0);
      s.action(name + "_check", GAME, 0.0F, (mc, a) -> {
         this.recording = false;
         if (this.observer != null) {
            this.observer = null;
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }

         this.check(a, name);
      });
   }

   private void check(ClientAudit.Script a, String name) {
      List<double[]> r = new ArrayList<>(this.rows);
      int backward = 0;
      int locked = 0;
      double spread = 0.0;
      double logical = 0.0;
      double travel = 0.0;
      List<Double> speed = new ArrayList<>();
      List<Double> feetSpeed = new ArrayList<>();

      for (int i = 0; i < r.size(); i++) {
         double[] q = r.get(i);
         double[] f = r.getFirst();
         spread = Math.max(spread, Math.hypot(q[2] - q[4] - (f[2] - f[4]), q[3] - q[5] - (f[3] - f[5])));
         logical = Math.max(logical, Math.hypot(q[6] - q[4] - (f[6] - f[4]), q[7] - q[5] - (f[7] - f[5])));
         travel = Math.max(travel, Math.hypot(q[4] - f[4], q[5] - f[5]));
         if (q[9] == 1.0) {
            locked++;
         }

         if (i != 0) {
            double[] p = r.get(i - 1);
            double dt = q[0] - p[0];
            double wall = q[1] - p[1];
            if (dt <= 0.0) {
               backward++;
            }

            speed.add(wall > 0.0 ? Math.hypot(q[2] - p[2], q[3] - p[3]) / wall : 0.0);
            feetSpeed.add(wall > 0.0 ? Math.hypot(q[6] - p[6], q[7] - p[7]) / wall : 0.0);
         }
      }

      double[] pivot = outliers(speed);
      double[] feet = outliers(feetSpeed);
      LinkedHashMap<String, Object> row = new LinkedHashMap<>();
      row.put("frames", r.size());
      row.put("travelBlocks", travel);
      row.put("pivotMinusDrawnBodySpread", spread);
      row.put("logicalFeetMinusDrawnBodySpread", logical);
      row.put("effectClockBackwardSteps", backward);
      row.put("pivotWorstNeighbourRatio", pivot[0]);
      row.put("pivotOutliers", (int)pivot[1]);
      row.put("logicalFeetWorstNeighbourRatio", feet[0]);
      row.put("logicalFeetOutliers", (int)feet[1]);
      row.put("lockedFrames", locked);
      row.put("rows_effect_frameclock_pivotXZ_bodyXZ_feetXZ_dodgeAge_locked", r);
      this.report.put(name, row);
      HageQa.result(
         a,
         "harpe_dodge_" + name,
         r.size() >= 15 && travel > 1.0 && backward == 0 && pivot[1] == 0.0 && spread < 0.02 && locked == 0,
         String.format(
            Locale.ROOT,
            "%d frames, body travel %.2f, pivot-body spread %.4f (logical feet %.3f), worst step ratio x%.2f, %d outliers, %d backward, %d locked",
            r.size(),
            travel,
            spread,
            logical,
            pivot[0],
            (int)pivot[1],
            backward,
            locked
         )
      );
   }

   private static double[] outliers(List<Double> speed) {
      double worst = 0.0;
      int count = 0;

      for (int i = 0; i < speed.size(); i++) {
         double prev = i > 0 ? speed.get(i - 1) : speed.get(i);
         double next = i + 1 < speed.size() ? speed.get(i + 1) : speed.get(i);
         worst = Math.max(worst, speed.get(i) / (Math.max(prev, next) + 0.001));
         if (speed.get(i) > 2.5 * Math.max(prev, next) + 0.02) {
            count++;
         }
      }

      return new double[]{worst, count};
   }

   private static double dodgeAge(Minecraft mc) {
      CloverDodgePayload d = ClientDodge.accepted(mc.player);
      return d == null ? -1.0 : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) - d.startTick();
   }

   private void frame() {
      this.frameTicks = this.frameTicks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      if (this.observer != null) {
         this.place();
      }
   }

   private void pivot(int owner, double now, double x, double z) {
      Minecraft mc = Minecraft.getInstance();
      if (this.recording && mc.player != null && owner == mc.player.getId() && CloverEffectClock.frame() != this.lastFrame) {
         this.lastFrame = CloverEffectClock.frame();
         float part = CloverEffectClock.partial();
         Vec3 feet = mc.player.getPosition(part);
         Vec3 body = ClientDodgePose.renderFeet(mc.player, part, feet);
         ClientMarsEffects.Run run = ClientMarsEffects.run(owner, this.start, "mars_harpe");
         this.rows.add(new double[]{now, this.frameTicks, x, z, body.x, body.z, feet.x, feet.z, dodgeAge(mc), run != null && run.formed != null ? 1.0 : 0.0});
      }
   }

   private void place() {
      float[] look = CloverAimMath.rotation(this.lookAt.subtract(this.eyeAt));
      this.observer.snapTo(this.eyeAt.x, this.eyeAt.y - this.observer.getEyeHeight(), this.eyeAt.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }
}
