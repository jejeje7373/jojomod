package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MarsFixesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String HARPE = "mars_harpe";
   private static final String ARMOR = "mars_nemean_armor";
   private static final int SITE = 1392;
   private static final double TURN = 3.0;
   private static boolean listening;
   private static MarsFixesScenario live;
   private static final Map<Integer, String> NAMES = Map.of(0, "front", 90, "side", 180, "back");
   private static final double CLOSE = 1.9;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private final List<double[]> blade = new ArrayList<>();
   private final Matrix4f shin = new Matrix4f();
   private final Vector3f foot = new Vector3f();
   private Vec3 home;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private CameraType oldView;
   private long pressed;
   private long start = -1L;
   private long armorCast;
   private double turnStart;
   private boolean turning;
   private boolean injected;
   private boolean hudHidden;
   private boolean walking;
   private boolean swapped;
   private double frameTicks;
   private int fov;
   private float yaw0;
   private int wornFrames;
   private int submittedFrames;
   private double viewAngle = Double.NaN;
   private double stride;
   private double strideMax;
   private double moveMax;
   private double walkAnimMax;
   private ArmorStand observer;

   @Override
   public String description() {
      return "Nemean Armor close-ups on the submitted rig in every state; Harpe blades smooth through turn, pitch, resync and lock";
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.turn();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.countWorn();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.playerTick(e.getEntity(), true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.playerTick(e.getEntity(), false);
            }
         });
      }

      CloverMarsWorldVisuals.observeHarpeBlade((owner, now, x, y, z) -> {
         if (live != null) {
            live.bladeDrawn(owner, now, x, y, z);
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
            int y = level.getChunk(87, 87).getHeight(Types.MOTION_BLOCKING, 1392, 1392) + 1;
            p.teleportTo(level, 1392.5, y, 1392.5, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "book_equipped", GAME, 0.2F, 12.0F, mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars")
      );
      HageQa.drawBook(s, "mars_book", "mars");
      s.action("level_view", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(0.0F);
      });
      clearMobs(s, "harpe");
      this.cast(s, "mars_harpe");
      s.action("start_turn", GAME, 0.0F, (mc, a) -> {
         this.yaw0 = mc.player.getYRot();
         this.turnStart = this.frameTicks;
         this.injected = false;
         this.turning = true;
         this.blade.clear();
      });
      s.waitFor("harpe_blades_formed", GAME, 0.0F, 6.0F, mc -> {
         ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_harpe");
         return run != null && run.formed == null && CloverEffectClock.now() - this.start >= 36.0;
      });
      s.capture("harpe_formed_turning_back", GAME, 0.0F);
      s.waitFor("harpe_past_lock", GAME, 0.0F, 8.0F, mc -> {
         ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_harpe");
         return run != null && run.formed != null && CloverEffectClock.now() - this.start >= 54.0;
      });
      s.action("stop_turn", GAME, 0.0F, (mc, a) -> {
         this.turning = false;
         mc.player.setXRot(0.0F);
      });
      s.action("harpe_frame_steps", GAME, 0.0F, this::bladeReport);
      s.waitFor("harpe_over", GAME, 0.5F, 8.0F, mc -> {
         ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_harpe");
         return run == null || run.finished(mc.level.getGameTime());
      });
      s.action("face_north", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
      });
      clearMobs(s, "armor");
      this.cast(s, "mars_nemean_armor");
      s.action("note_armor_cast", GAME, 0.0F, (mc, a) -> this.armorCast = this.start);
      s.action("close_camera_on", GAME, 0.3F, (mc, a) -> {
         this.fov = (Integer)mc.options.fov().get();
         this.hudHidden = mc.gui.hud.isHidden();
         if (!this.hudHidden) {
            mc.gui.hud.toggle();
         }

         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.fov().set(70);
         this.view(mc, 90.0);
      });
      s.capture("armor_cast_side", GAME, 0.1F);
      s.waitFor(
         "armor_formed",
         GAME,
         0.0F,
         6.0F,
         mc -> CloverMarsStatus.of(mc.player).armorHp() > 0.0F
            && ClientMarsEffects.run(mc.player.getId(), this.start, "mars_nemean_armor") != null
            && ClientMarsEffects.run(mc.player.getId(), this.start, "mars_nemean_armor").formed != null
      );
      s.action("count_worn_frames", GAME, 0.5F, (mc, a) -> {
         this.wornFrames = 0;
         this.submittedFrames = 0;
      });

      for (int angle : new int[]{0, 90, 180}) {
         s.action("idle_view_" + angle, GAME, 0.0F, (mc, a) -> this.view(mc, angle));
         s.check(
            "worn_armor_idle_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_idle_" + NAMES.get(angle), GAME, 0.15F);
      }

      clearMobs(s, "guard");
      s.action("guard", GAME, 0.6F, (mc, a) -> mc.options.keyUse.setDown(true));
      s.waitFor("guarding", GAME, 0.0F, 4.0F, mc -> CloverMarsStatus.of(mc.player).guarding());

      for (int angle : new int[]{0, 90, 180}) {
         s.action("guard_view_" + angle, GAME, 0.3F, (mc, a) -> this.view(mc, angle));
         s.check("guard_clean_" + angle, GAME, 0.0F, mc -> mc.player.hurtTime == 0 && mc.player.onGround());
         s.check(
            "worn_armor_guard_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_guard_" + NAMES.get(angle), GAME, 0.1F);
      }

      s.action("guard_release", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(false));

      for (int angle : new int[]{0, 90, 180}) {
         s.action("dodge_" + angle, GAME, 1.3F, (mc, a) -> {
            this.view(mc, angle);
            this.pressed = mc.level.getGameTime();
            mc.options.keyLeft.setDown(true);
            KeyMapping.click(ClientMarsDefense.DODGE.getKey());
         });
         s.waitFor("mid_dodge_" + angle, GAME, 0.0F, 3.0F, mc -> {
            CloverDodgePayload dodge = ClientDodge.accepted(mc.player);
            double age = dodge == null ? -1.0 : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) - dodge.startTick();
            return dodge != null && dodge.startTick() >= this.pressed && age >= 1.5 && age <= 3.5;
         });
         s.check(
            "worn_armor_dodge_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_dodge_" + NAMES.get(angle), GAME, 0.0F);
         s.action("dodge_release_" + angle, GAME, 0.0F, (mc, a) -> mc.options.keyLeft.setDown(false));
      }

      s.waitFor("armor_cooled_down", GAME, 0.0F, 20.0F, mc -> mc.level.getGameTime() - this.armorCast >= 325L && !ClientMarsEffects.wearing(mc.player.getId()));
      clearMobs(s, "moving");
      this.cast(s, "mars_nemean_armor");
      s.waitFor(
         "armor_formed_again",
         GAME,
         0.0F,
         6.0F,
         mc -> CloverMarsStatus.of(mc.player).armorHp() > 0.0F
            && ClientMarsEffects.run(mc.player.getId(), this.start, "mars_nemean_armor") != null
            && ClientMarsEffects.run(mc.player.getId(), this.start, "mars_nemean_armor").formed != null
      );
      s.action("walk", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(true);
         this.walking = true;
         this.strideMax = this.moveMax = this.walkAnimMax = 0.0;
      });
      s.action(
         "walk_warm_up",
         GAME,
         1.2F,
         (mc, a) -> HageQa.result(
            a,
            "walk_has_stride",
            this.strideMax > 2.0,
            String.format(
               "max foot split %.2f rig px over 1.2 s of walking (speed %.3f b/tick, walkAnimation %.3f, active cast %s)",
               this.strideMax,
               this.moveMax,
               this.walkAnimMax,
               ClientCasts.active(mc.player.getId(), mc.level.getGameTime())
            )
         )
      );

      for (int angle : new int[]{90, 180}) {
         s.action("walk_view_" + angle, GAME, 0.0F, (mc, a) -> this.view(mc, angle));
         s.waitFor("walk_contact_" + angle, GAME, 0.1F, 3.0F, mc -> Math.abs(this.stride) >= 0.9 * this.strideMax);
         s.check(
            "worn_armor_walk_contact_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_walk_contact_" + NAMES.get(angle), GAME, 0.0F);
         s.waitFor("walk_passing_" + angle, GAME, 0.0F, 3.0F, mc -> Math.abs(this.stride) <= 0.12 * this.strideMax);
         s.check(
            "worn_armor_walk_passing_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_walk_passing_" + NAMES.get(angle), GAME, 0.0F);
      }

      s.action("sprint", GAME, 0.0F, (mc, a) -> {
         mc.options.keySprint.setDown(true);
         mc.player.setSprinting(true);
         this.strideMax = this.moveMax = 0.0;
         mc.player.setYRot(mc.player.getYRot() + 180.0F);
      });

      for (int angle : new int[]{90, 180}) {
         s.action("sprint_view_" + angle, GAME, 0.6F, (mc, a) -> this.view(mc, angle));
         s.waitFor("sprint_contact_" + angle, GAME, 0.0F, 3.0F, mc -> mc.player.isSprinting() && Math.abs(this.stride) >= 0.9 * this.strideMax);
         s.check(
            "worn_armor_sprint_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_sprint_" + NAMES.get(angle), GAME, 0.0F);
      }

      s.action("stop_moving", GAME, 0.0F, (mc, a) -> {
         a.log(String.format("sprint: max foot split %.2f rig px, speed %.3f b/tick", this.strideMax, this.moveMax));
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.player.setSprinting(false);
         this.walking = false;
      });

      for (int angle : new int[]{90, 180}) {
         s.action("m1_view_" + angle, GAME, 0.9F, (mc, a) -> {
            this.view(mc, angle);
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor("m1_contact_" + angle, GAME, 0.0F, 3.0F, mc -> {
            MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
            double tick = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            return state.active(tick) && state.localFrames(tick) >= MeleeComboChain.contactFrame(state.step());
         });
         s.check(
            "worn_armor_m1_contact_" + NAMES.get(angle),
            GAME,
            0.0F,
            mc -> ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F
         );
         s.capture("armor_m1_contact_" + NAMES.get(angle), GAME, 0.0F);
      }

      s.action(
         "worn_frames_on_submitted_body",
         GAME,
         0.2F,
         (mc, a) -> HageQa.result(
            a,
            "armor_rides_submitted_body",
            this.wornFrames > 30 && this.submittedFrames >= 0.98 * this.wornFrames,
            this.submittedFrames + " of " + this.wornFrames + " worn frames"
         )
      );
      s.action("restore_player", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyUse.setDown(false);
         mc.options.keyLeft.setDown(false);
         mc.options.keySprint.setDown(false);
         this.viewAngle = Double.NaN;
         this.turning = false;
         this.walking = false;
         CloverClientConfig.clearFramingPreview();
         if (this.fov > 0) {
            mc.options.fov().set(this.fov);
         }

         if (mc.gui.hud.isHidden() != this.hudHidden) {
            mc.gui.hud.toggle();
         }

         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         live = null;
         CloverMarsWorldVisuals.observeHarpeBlade(null);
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

   private void cast(ClientAudit.Script s, String move) {
      s.action(move + "_key", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.start = -1L;
         HageQa.castPage(mc, move);
      });
      s.waitFor(move + "_cast", GAME, 0.0F, 9.0F, mc -> {
         CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), move);
         if (event != null && event.start() >= this.pressed - 5L) {
            this.start = event.start();
            return true;
         } else {
            return false;
         }
      });
   }

   private static void clearMobs(ClientAudit.Script s, String name) {
      s.command("clear_mobs_" + name, GAME, 0.0F, "kill @e[type=minecraft:slime]");
   }

   private void view(Minecraft mc, double angle) {
      this.viewAngle = angle;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      this.place(mc);
      mc.setCameraEntity(this.observer);
   }

   private void place(Minecraft mc) {
      LocalPlayer p = mc.player;
      float part = CloverEffectClock.partial();
      double yaw = Math.toRadians(p.getYRot() + this.viewAngle);
      Vec3 feet = ClientDodgePose.renderFeet(p, part, p.getPosition(part));
      Vec3 chest = feet.add(0.0, 1.15, 0.0);
      Vec3 eye = chest.add(-Math.sin(yaw) * 1.9, 0.05, Math.cos(yaw) * 1.9);
      if (this.observer == null) {
         this.observer = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      }

      float[] look = CloverAimMath.rotation(chest.subtract(eye));
      this.observer.snapTo(eye.x, eye.y - this.observer.getEyeHeight(), eye.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }

   private void turn() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null) {
         this.frameTicks = this.frameTicks + mc.getDeltaTracker().getGameTimeDeltaTicks();
         if (!Double.isNaN(this.viewAngle) && mc.getCameraEntity() == this.observer) {
            this.place(mc);
         }

         if (this.turning) {
            double t = this.frameTicks - this.turnStart;
            mc.player.setYRot((float)(this.yaw0 + 3.0 * t));
            double phase = t / 40.0 - Math.floor(t / 40.0);
            double tri = phase < 0.25 ? -4.0 * phase : (phase < 0.75 ? -1.0 + 4.0 * (phase - 0.25) : 1.0 - 4.0 * (phase - 0.75));
            mc.player.setXRot((float)(40.0 * tri));
            if (!this.injected && mc.level.getGameTime() - this.start >= 25L) {
               this.injected = true;
               mc.level.setTimeFromServer(mc.level.getGameTime() - 6L);
            }
         }
      }
   }

   private void playerTick(Entity entity, boolean pre) {
      Minecraft mc = Minecraft.getInstance();
      if (entity == mc.player) {
         if (pre && this.walking && this.observer != null && mc.getCameraEntity() == this.observer) {
            this.swapped = true;
            mc.setCameraEntity(mc.player);
         } else if (!pre && this.swapped) {
            this.swapped = false;
            if (mc.getCameraEntity() == mc.player) {
               mc.setCameraEntity(this.observer);
            }
         }
      }
   }

   private void countWorn() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && ClientMarsEffects.wearing(mc.player.getId())) {
         this.wornFrames++;
         CloverModeBones.Bones body = CloverModeBones.submitted(mc.player.getId());
         if (body != null) {
            this.submittedFrames++;
            body.pose().boneMatrix("bipedLeftShin", 1.0F, this.shin).transformPosition(-2.0F, 1.0F, 0.0F, this.foot);
            double left = this.foot.z;
            body.pose().boneMatrix("bipedRightShin", 1.0F, this.shin).transformPosition(2.0F, 1.0F, 0.0F, this.foot);
            this.stride = left - this.foot.z;
            this.strideMax = Math.max(this.strideMax, Math.abs(this.stride));
            this.moveMax = Math.max(this.moveMax, Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo));
            this.walkAnimMax = Math.max(this.walkAnimMax, (double)mc.player.walkAnimation.speed(CloverEffectClock.partial()));
         }
      }
   }

   private void bladeDrawn(int owner, double now, double x, double y, double z) {
      Minecraft mc = Minecraft.getInstance();
      if (this.turning && mc.player != null && owner == mc.player.getId() && !(now - this.start >= 53.0)) {
         if (this.blade.isEmpty() || this.blade.getLast()[9] != CloverEffectClock.frame()) {
            ClientMarsEffects.Run run = ClientMarsEffects.run(owner, this.start, "mars_harpe");
            float part = CloverEffectClock.partial();
            Vec3 feet = mc.player.getPosition(part);
            this.blade
               .add(
                  new double[]{
                     now,
                     CloverEffectClock.raw(),
                     this.frameTicks - this.turnStart,
                     x - feet.x,
                     y - feet.y,
                     z - feet.z,
                     mc.player.getViewYRot(part),
                     mc.player.getViewXRot(part),
                     run != null && run.formed != null ? 1.0 : 0.0,
                     CloverEffectClock.frame()
                  }
               );
         }
      }
   }

   private void bladeReport(Minecraft mc, ClientAudit.Script a) throws Exception {
      List<Double> rate = new ArrayList<>();
      List<Double> within = new ArrayList<>();
      List<Double> across = new ArrayList<>();
      List<Double> lag = new ArrayList<>();
      List<Double> dts = new ArrayList<>();
      List<Double> speed = new ArrayList<>();
      int backward = 0;
      int rawBack = 0;
      int rawSkip = 0;
      int lockFrame = -1;
      double lo = 90.0;
      double hi = -90.0;
      double dyLo = 99.0;
      double dyHi = -99.0;

      for (int i = 1; i < this.blade.size(); i++) {
         double[] p = this.blade.get(i - 1);
         double[] q = this.blade.get(i);
         double dt = q[0] - p[0];
         double wall = q[2] - p[2];
         double rawDt = q[1] - p[1];
         dts.add(dt);
         if (dt <= 0.0) {
            backward++;
         }

         if (rawDt < 0.0) {
            rawBack++;
         }

         if (rawDt > wall + 1.5) {
            rawSkip++;
         }

         speed.add(wall > 0.0 ? Math.sqrt(sq(q[3] - p[3]) + sq(q[4] - p[4]) + sq(q[5] - p[5])) / wall : 0.0);
         if (q[8] == 1.0 && p[8] == 0.0) {
            lockFrame = i - 1;
         }

         if (q[8] != 1.0 && !(wall <= 0.0)) {
            lo = Math.min(lo, q[7]);
            hi = Math.max(hi, q[7]);
            dyLo = Math.min(dyLo, q[4]);
            dyHi = Math.max(dyHi, q[4]);
            double from = Math.toDegrees(Math.atan2(-p[3], p[5]));
            double to = Math.toDegrees(Math.atan2(-q[3], q[5]));
            double step = Mth.wrapDegrees(to - from) / wall;
            rate.add(step);
            (Math.floor(q[0]) != Math.floor(p[0]) ? across : within).add(step);
            lag.add(Mth.wrapDegrees(to - q[6]));
         }
      }

      List<Integer> outliers = new ArrayList<>();
      double worst = 0.0;

      for (int i = 0; i < speed.size(); i++) {
         double prev = i > 0 ? speed.get(i - 1) : speed.get(i);
         double next = i + 1 < speed.size() ? speed.get(i + 1) : speed.get(i);
         double ratio = speed.get(i) / (Math.max(prev, next) + 0.001);
         worst = Math.max(worst, ratio);
         if (speed.get(i) > 2.5 * Math.max(prev, next) + 0.02) {
            outliers.add(i + 1);
         }
      }

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("frames", this.blade.size());
      out.put("span_effect_ticks", this.blade.isEmpty() ? 0.0 : this.blade.getLast()[0] - this.blade.getFirst()[0]);
      out.put("turn_deg_per_frame_tick", 3.0);
      out.put("effect_clock_dt", stats(dts));
      out.put("effect_clock_backward_steps", backward);
      out.put("raw_clock_backward_steps", rawBack);
      out.put("raw_clock_forward_skips", rawSkip);
      out.put("held_yaw_rate", stats(rate));
      out.put("held_within_tick", stats(within));
      out.put("held_across_tick", stats(across));
      out.put("held_blade_minus_view_yaw_deg", stats(lag));
      out.put("held_pitch_range_deg", new double[]{lo, hi});
      out.put("held_blade_dy_range", new double[]{dyLo, dyHi});
      out.put("speed_blocks_per_frame_tick", stats(speed));
      out.put("speed_worst_neighbour_ratio", worst);
      out.put("speed_outlier_rows", outliers);
      out.put("lock_row", lockFrame);
      out.put("lock_speeds_around", lockFrame < 1 ? List.of() : speed.subList(Math.max(0, lockFrame - 3), Math.min(speed.size(), lockFrame + 4)));
      out.put("rows_effect_raw_frameclock_dx_dy_dz_viewYaw_viewPitch_locked_frame", new ArrayList<>(this.blade));
      Files.writeString(a.output().resolve("mars-harpe-frame-steps.json"), new GsonBuilder().setPrettyPrinting().create().toJson(out));
      Map<String, Object> all = stats(rate);
      double mean = (Double)all.get("mean");
      double sd = (Double)all.get("sd");
      long locked = this.blade.stream().filter(r -> r[8] == 1.0).count();
      a.log("Harpe frame steps: " + out.entrySet().stream().filter(e -> !e.getKey().startsWith("rows")).toList());
      HageQa.result(
         a,
         "effect_clock_monotonic_across_resync",
         backward == 0 && rawBack >= 1,
         String.format("%d backward effect steps over %d frames; raw clock rewound %d times, skipped ahead %d", backward, dts.size(), rawBack, rawSkip)
      );
      HageQa.result(
         a,
         "harpe_blade_follows_every_frame",
         rate.size() > 40 && backward == 0 && outliers.isEmpty() && Math.abs(mean - 3.0) < 0.3 && sd < 0.5 && hi - lo >= 60.0 && locked >= 3L,
         String.format(
            "held yaw %.3f sd %.3f deg/tick over %d frames, pitch %.0f..%.0f, %d outliers (worst x%.2f), %d locked frames",
            mean,
            sd,
            rate.size(),
            lo,
            hi,
            outliers.size(),
            worst,
            locked
         )
      );
   }

   private static double sq(double v) {
      return v * v;
   }

   private static Map<String, Object> stats(List<Double> v) {
      Map<String, Object> m = new LinkedHashMap<>();
      double sum = 0.0;
      double sq = 0.0;
      double lo = Double.POSITIVE_INFINITY;
      double hi = Double.NEGATIVE_INFINITY;

      for (double d : v) {
         sum += d;
         sq += d * d;
         lo = Math.min(lo, d);
         hi = Math.max(hi, d);
      }

      double mean = v.isEmpty() ? 0.0 : sum / v.size();
      m.put("n", v.size());
      m.put("mean", mean);
      m.put("sd", v.isEmpty() ? 0.0 : Math.sqrt(Math.max(0.0, sq / v.size() - mean * mean)));
      m.put("min", v.isEmpty() ? 0.0 : lo);
      m.put("max", v.isEmpty() ? 0.0 : hi);
      return m;
   }
}
