package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class MarsHarpeAimScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String HARPE = "mars_harpe";
   private static final int SITE = 1456;
   private static boolean listening;
   private static MarsHarpeAimScenario live;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private final List<Map<String, Object>> report = new ArrayList<>();
   private final List<Mob> dummies = new ArrayList<>();
   private final int[] steady = new int[1];
   private Vec3 home;
   private Vec3 origin;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private CameraType oldView;
   private long pressed;
   private long start = -1L;
   private Vec3 aimFrom;
   private Vec3 aimTo;
   private double sweepAt = Double.MAX_VALUE;
   private static final double SWEEP = 4.0;
   private boolean ready;
   private ArmorStand observer;
   private Vec3 eyeAt;
   private Vec3 lookAt;

   @Override
   public String description() {
      return "Harpe: contacts from half a block to max range, a short aim, a mid-volley sweep, a wall that blocks, mid-volley views";
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
            }
         });
      }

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
      s.command("easy", GAME, 0.0F, "difficulty easy");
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
            int y = level.getChunk(91, 91).getHeight(Types.MOTION_BLOCKING, 1456, 1456) + 1;
            this.origin = new Vec3(1456.5, y, 1456.5);
            p.teleportTo(level, this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "book_equipped", GAME, 0.2F, 12.0F, mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars")
      );
      HageQa.drawBook(s, "mars_book", "mars");
      this.volley(s, "gap_half", new double[][]{{0.0, 1.1}}, new Vec3(0.0, 0.0, -3.1), null, null, 10);
      this.volley(s, "range_1", new double[][]{{0.0, 1.0}}, new Vec3(0.0, 0.0, -3.0), null, "first", 10);
      this.volley(s, "range_3", new double[][]{{0.0, 3.0}}, null, null, "side", 10);
      this.volley(s, "range_max", new double[][]{{0.0, CloverMarsKit.page("mars_harpe").range()}}, null, null, null, 10);
      this.volley(s, "aim_short", new double[][]{{0.0, 3.0}}, new Vec3(0.0, 0.0, -2.5), null, null, 10);
      this.volley(s, "graze_head", new double[][]{{0.0, 3.0}}, new Vec3(0.0, 2.2, -3.0), null, null, 10);
      double b = Math.toRadians(50.0);
      this.volley(
         s,
         "sweep",
         new double[][]{{0.0, 5.0}, {5.0 * Math.sin(b), 5.0 * Math.cos(b)}},
         new Vec3(0.0, 0.0, -5.0),
         new Vec3(5.0 * Math.sin(b), 0.0, -5.0 * Math.cos(b)),
         "third",
         -1
      );
      this.volley(s, "wall", new double[][]{{0.0, 6.0}}, null, null, null, 0);
      this.volley(s, "lane_open", new double[][]{{0.25, 5.5}}, new Vec3(1.5, 0.0, -9.0), null, null, 10, true);
      this.volley(s, "lane_hidden", new double[][]{{0.25, 5.5}}, new Vec3(1.5, 0.0, -9.0), null, null, 0, false);
      s.action(
         "harpe_aim_report",
         GAME,
         0.0F,
         (mc, a) -> Files.writeString(a.output().resolve("mars-harpe-aim.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report))
      );
      s.action("restore_player", GAME, 0.0F, (mc, a) -> {
         this.aimFrom = null;
         this.observer = null;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         live = null;
         HageQa.onServer(mc, p -> {
            this.dummies.forEach(Entity::discard);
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

   private void volley(ClientAudit.Script s, String name, double[][] spots, Vec3 point, Vec3 sweep, String view, int want) {
      this.volley(s, name, spots, point, sweep, view, want, null);
   }

   private void volley(ClientAudit.Script s, String name, double[][] spots, Vec3 point, Vec3 sweep, String view, int want, Boolean snap) {
      s.command(name + "_clear_slimes", GAME, 0.0F, "kill @e[type=minecraft:slime]");
      s.action(name + "_stage", GAME, 0.2F, (mc, a) -> {
         this.ready = false;
         this.steady[0] = 0;
         this.sweepAt = Double.MAX_VALUE;
         this.start = -1L;
         HageQa.onServer(mc, p -> {
            this.dummies.forEach(Entity::discard);
            this.dummies.clear();
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);

            for (double[] spot : spots) {
               Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               m.setNoAi(true);
               m.setPersistenceRequired();
               m.setSilent(true);
               m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
               m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               m.setHealth(1000.0F);
               Vec3 at = this.local(spot[0], spot[1]);
               m.snapTo(at.x, this.origin.y, at.z, 180.0F, 0.0F);
               p.level().addFreshEntity(m);
               this.dummies.add(m);
            }

            return null;
         });
         mc.player.setYRot(0.0F);
         mc.player.setXRot(0.0F);
         Vec3 chest = this.local(spots[0][0], spots[0][1]).add(0.0, 1.0, 0.0);
         this.aimFrom = point == null ? chest : CloverMarsGeometry.world(this.origin, 0.0F, point);
         this.aimTo = sweep == null ? this.aimFrom : CloverMarsGeometry.world(this.origin, 0.0F, sweep);
         this.observer = null;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (sweep != null) {
            this.sweepAt = CloverMarsKit.page("mars_harpe").commit() + 1;
         }

         if (Boolean.FALSE.equals(snap)) {
            this.pillar(mc, Blocks.STONE.defaultBlockState());
         }
      });
      s.waitFor(name + "_aim_steady", GAME, 0.0F, 6.0F, mc -> this.ready);
      s.waitFor(name + "_cooldown", GAME, 0.0F, 8.0F, mc -> CloverMarsKit.cooldownLeft(mc.player, "mars_harpe", 0.0F) <= 0.0F);
      s.action(name + "_key", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.start = -1L;
         HageQa.castPage(mc, "mars_harpe");
      });
      s.waitFor(name + "_cast", GAME, 0.0F, 9.0F, mc -> {
         CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), "mars_harpe");
         if (event != null && event.start() >= this.pressed - 5L) {
            this.start = event.start();
            return true;
         } else {
            return false;
         }
      });
      if (want == 0 && snap == null) {
         s.waitFor(name + "_locked", GAME, 0.0F, 5.0F, mc -> {
            ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_harpe");
            return run != null && run.formed != null;
         });
         s.action(name + "_raise", GAME, 0.0F, (mc, a) -> this.wall(mc, Blocks.STONE.defaultBlockState()));
      }

      if (view != null) {
         s.waitFor(name + "_mid_volley", GAME, 0.0F, 6.0F, mc -> this.start >= 0L && mc.level.getGameTime() - this.start >= 57L);
         if (!"third".equals(view)) {
            s.action(name + "_eye", GAME, 0.0F, (mc, a) -> {
               Vec3 eye = this.origin.add(0.0, mc.player.getEyeHeight(), 0.0);
               if ("first".equals(view)) {
                  this.eyeAt = eye.add(0.0, 0.0, 0.35);
                  this.lookAt = this.aimFrom;
               } else {
                  this.eyeAt = this.local(-6.0, 1.5).add(0.0, 1.2, 0.0);
                  this.lookAt = this.local(0.0, 1.5).add(0.0, 1.2, 0.0);
               }

               this.observer = new ArmorStand(mc.level, this.eyeAt.x, this.eyeAt.y, this.eyeAt.z);
               this.place();
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               mc.setCameraEntity(this.observer);
            });
         }

         s.capture("harpe_mid_volley_" + view, GAME, 0.0F);
         s.action(name + "_shoulder", GAME, 0.0F, (mc, a) -> {
            this.observer = null;
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         });
      }

      s.waitFor(
         name + "_over", GAME, 0.0F, 8.0F, mc -> this.start >= 0L && mc.level.getGameTime() - this.start >= CloverMarsKit.page("mars_harpe").beat("end") + 2
      );
      s.action(
         name + "_contacts",
         GAME,
         0.0F,
         (mc, audit) -> {
            ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_harpe");
            List<CloverMarsEventPayload> events = run == null ? List.of() : run.events();
            int[] contacts = new int[this.dummies.size()];
            int resolved = 0;
            List<double[]> aims = new ArrayList<>();

            for (CloverMarsEventPayload e : events) {
               if (e.event().equals("hit") || e.event().equals("miss")) {
                  resolved++;

                  for (int i = 0; i < this.dummies.size(); i++) {
                     if (e.targetId() == this.dummies.get(i).getId()) {
                        contacts[i]++;
                     }
                  }
               }

               if (e.event().equals("aim")) {
                  Vec3 p = CloverMarsGeometry.local(e.origin(), e.yaw(), e.pos());
                  aims.add(new double[]{e.step(), Math.toDegrees(Math.atan2(p.x, -p.z)), Math.hypot(p.x, p.z)});
               }
            }

            double maxTurn = 0.0;
            double swept = 0.0;

            for (int ix = 1; ix < aims.size(); ix++) {
               maxTurn = Math.max(maxTurn, Math.abs(aims.get(ix)[1] - aims.get(ix - 1)[1]));
            }

            if (aims.size() > 1) {
               swept = Math.abs(aims.getLast()[1] - aims.getFirst()[1]);
            }

            double[] damage = HageQa.onServer(mc, p -> this.dummies.stream().mapToDouble(m -> 1000.0F - m.getHealth()).toArray());
            LinkedHashMap<String, Object> row = new LinkedHashMap<>();
            row.put("case", name);
            row.put("spots", spots);
            row.put("contacts", contacts);
            row.put("damage", damage);
            row.put("resolved", resolved);
            row.put("aims", aims);
            row.put("maxTurnDeg", maxTurn);
            row.put("sweptDeg", swept);
            this.report.add(row);
            String detail = "contacts "
               + Arrays.toString(contacts)
               + " damage "
               + Arrays.toString(damage)
               + " resolved "
               + resolved
               + " aims "
               + aims.size()
               + " maxTurn "
               + String.format(Locale.ROOT, "%.2f", maxTurn)
               + " swept "
               + String.format(Locale.ROOT, "%.1f", swept);
            double turn = CloverMarsKit.page("mars_harpe").turn();
            Vec3 feet = this.local(spots[0][0], spots[0][1]);
            long onFeet = events.stream().filter(ex -> ex.event().equals("aim") && Math.hypot(ex.pos().x - feet.x, ex.pos().z - feet.z) < 0.05).count();
            row.put("aimsOnFirstDummy", onFeet);
            if (snap != null) {
               HageQa.result(
                  audit,
                  "harpe_" + name,
                  contacts[0] == want && resolved == 10 && aims.size() == 10 && (snap ? onFeet == 10L && damage[0] > 0.0 : onFeet == 0L && damage[0] == 0.0),
                  detail + " onFeet " + onFeet
               );
            } else if (want < 0) {
               HageQa.result(
                  audit,
                  "harpe_" + name,
                  contacts[0] >= 2 && contacts[1] >= 3 && resolved == 10 && aims.size() == 10 && maxTurn <= turn + 0.01 && swept >= 35.0,
                  detail
               );
            } else {
               HageQa.result(audit, "harpe_" + name, contacts[0] == want && resolved == 10 && aims.size() == 10 && (want == 0 || damage[0] > 0.0), detail);
            }

            this.aimFrom = null;
            this.observer = null;
            this.eyeAt = null;
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      if (want == 0 && snap == null) {
         s.action(name + "_lower", GAME, 0.0F, (mc, a) -> this.wall(mc, Blocks.AIR.defaultBlockState()));
      }

      if (Boolean.FALSE.equals(snap)) {
         s.action(name + "_lower", GAME, 0.0F, (mc, a) -> this.pillar(mc, Blocks.AIR.defaultBlockState()));
      }
   }

   private void wall(Minecraft mc, BlockState state) throws Exception {
      HageQa.onServer(mc, p -> {
         int z = (int)Math.floor(this.local(0.0, 3.0).z);
         int y = (int)this.origin.y;

         for (int x = (int)Math.floor(this.origin.x) - 8; x <= (int)Math.floor(this.origin.x) + 8; x++) {
            for (int dy = 0; dy < 8; dy++) {
               p.level().setBlockAndUpdate(new BlockPos(x, y + dy, z), state);
            }
         }

         return null;
      });
   }

   private void pillar(Minecraft mc, BlockState state) throws Exception {
      HageQa.onServer(mc, p -> {
         Vec3 at = this.local(0.0, 4.0);

         for (int dy = 0; dy < 3; dy++) {
            p.level().setBlockAndUpdate(BlockPos.containing(at.x, this.origin.y + dy, at.z), state);
         }

         return null;
      });
   }

   private Vec3 local(double right, double forward) {
      return CloverMarsGeometry.world(this.origin, 0.0F, new Vec3(right, 0.0, -forward));
   }

   private void frame(float partial) {
      Minecraft mc = Minecraft.getInstance();
      if (this.aimFrom != null && mc.player != null && mc.level != null) {
         if (this.observer != null) {
            this.place();
         } else {
            double age = this.start < 0L ? -1.0 : (float)mc.level.getGameTime() + partial - (float)this.start;
            double u = Math.clamp((age - this.sweepAt) / 4.0, 0.0, 1.0);
            if (this.aim(mc, this.aimFrom.lerp(this.aimTo, u))) {
               this.ready = true;
            }
         }
      }
   }

   private void place() {
      float[] look = CloverAimMath.rotation(this.lookAt.subtract(this.eyeAt));
      this.observer.snapTo(this.eyeAt.x, this.eyeAt.y - this.observer.getEyeHeight(), this.eyeAt.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }

   private boolean aim(Minecraft mc, Vec3 point) {
      LocalPlayer player = mc.player;
      Camera camera = mc.gameRenderer.mainCamera();
      if (camera.isInitialized() && camera.entity() == player) {
         float[] wanted = CloverAimMath.rotation(point.subtract(camera.position()));
         float tilt = CloverClientConfig.cameraTilt();
         float lo = -90.0F;
         float hi = 90.0F;

         for (int i = 0; i < 40; i++) {
            float mid = (lo + hi) * 0.5F;
            if (CloverCameraMath.lensPitch(CloverCameraMath.cameraPitch(mid, tilt), CloverClientConfig.cameraHeight()) < wanted[1]) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         float gain = point.distanceTo(player.getEyePosition()) > 2.5 ? 1.0F : 0.35F;
         float yaw = player.getYRot() + gain * Mth.wrapDegrees(wanted[0] - player.getYRot());
         float pitch = player.getXRot() + gain * ((lo + hi) * 0.5F - player.getXRot());
         player.setYRot(yaw);
         player.setXRot(pitch);
         player.yRotO = yaw;
         player.xRotO = pitch;
         player.setYHeadRot(yaw);
         Vec3[] ray = CloverShoulderAim.ray(player);
         double off = Double.POSITIVE_INFINITY;
         if (ray != null) {
            Vec3 line = ray[1].subtract(ray[0]).normalize();
            Vec3 to = point.subtract(ray[0]);
            off = to.subtract(line.scale(to.dot(line))).length();
         }

         this.steady[0] = off < 0.1 ? this.steady[0] + 1 : 0;
         return this.steady[0] >= 10;
      } else {
         return false;
      }
   }
}
