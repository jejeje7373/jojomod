package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.npc.NpcLooks;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class OutfitRigScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final double SPRINT = 0.2806;
   private static final List<List<String>> GROUPS = List.of(
      List.of("luck", "nebra", "julius", "vanessa", "old_woman"),
      List.of("mars", "mimosa", "klaus", "marx", "lotus", "heath"),
      List.of("heath_helper", "salim", "mysterious_mage", "nozel", "william", "nacht")
   );
   private final List<RemotePlayer> figures = new ArrayList<>();
   private ClientAudit.Script script;
   private String groupName = "";
   private boolean moving;
   private int tick;
   private int shotIndex;
   private int savedFov;
   private int failuresBefore;
   private double floor;
   private Vec3 spot = Vec3.ZERO;
   private Vec3 camera = Vec3.ZERO;
   private float cameraYaw;
   private float cameraPitch;
   private static int nextId = 1400000;

   @Override
   public String description() {
      return "Articulated Unreal rig audit across Luck, Fuegoleon and all cloth/skirt/tunic/cape outfit families during idle, sprint and crouch";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.command("stage", ANY, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");

      for (String command : List.of(
         "gamemode creative @a",
         "clear @a",
         "time set 6000",
         "weather clear",
         "gamerule spawn_mobs false",
         "gamerule advance_time false",
         "kill @e[type=!minecraft:player]",
         "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ -90 28"
      )) {
         s.command("prepare", ANY, 0.4F, command);
      }

      s.action("setup", ANY, 1.0F, (mc, audit) -> {
         this.floor = mc.player.getY();
         this.savedFov = (Integer)mc.options.fov().get();
         this.failuresBefore = CharacterRenderer.stats().failures();
         mc.options.fov().set(48);
         hideHud(mc, true);
         NeoForge.EVENT_BUS.addListener(this::onPreTick);
         NeoForge.EVENT_BUS.addListener(this::onPostTick);
      });
      s.command("luck_outfit", ANY, 0.2F, "clover appearance set outfit luck_black_bulls @p");
      s.command("luck_hair", ANY, 0.2F, "clover appearance set hair luck @p");
      s.command("luck_pos", ANY, 0.4F, "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s 16.5 ~ 16.5 -90 32");
      s.waitFor("luck_drawn", ANY, 0.4F, 20.0F, mc -> CharacterRenderer.drawnTier(mc.player.getId()) >= 0);
      s.action("luck_idle_view", ANY, 0.2F, (mc, a) -> {
         mc.player.getAbilities().flying = false;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.capture("luck_idle_back", ANY, 0.6F);
      s.action("luck_sprint_start", ANY, 0.2F, (mc, a) -> {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.capture("luck_sprint_back", ANY, 1.4F);
      s.action("luck_sprint_front_cam", ANY, 0.1F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
      s.capture("luck_sprint_front", ANY, 0.4F);
      s.action("luck_crouch_start", ANY, 0.1F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.keyShift.setDown(true);
      });
      s.capture("luck_crouch_back", ANY, 0.7F);
      s.action("luck_crouch_stop", ANY, 0.1F, (mc, a) -> mc.options.keyShift.setDown(false));
      s.command("fuegoleon_outfit", ANY, 0.2F, "clover appearance set outfit fuegoleon_crimson_lions @p");
      s.command("fuegoleon_pos", ANY, 0.4F, "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s 16.5 ~ 16.5 -90 16");
      s.waitFor("fuegoleon_drawn", ANY, 0.4F, 20.0F, mc -> CharacterRenderer.drawnTier(mc.player.getId()) >= 0);
      s.action("fuegoleon_sprint_start", ANY, 0.2F, (mc, a) -> {
         mc.player.getAbilities().flying = false;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.capture("fuegoleon_sprint_back", ANY, 1.6F);
      s.action("fuegoleon_sprint_stop", ANY, 0.1F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.command("spectate", ANY, 0.2F, "gamemode spectator @a");

      for (int g = 0; g < GROUPS.size(); g++) {
         List<String> looks = GROUPS.get(g);
         String name = "group" + (g + 1);
         s.action(name + "_spawn", ANY, 0.2F, (mc, a) -> {
            this.clearFigures(mc);

            for (int i = 0; i < looks.size(); i++) {
               RemotePlayer f = spawnRemote(mc, looks.get(i));
               f.snapTo(16.5 + i % 2 * 0.5, this.floor, 14.0 + i * 1.45, -90.0F, 0.0F);
               f.setYBodyRot(-90.0F);
               f.setYHeadRot(-90.0F);
               this.figures.add(f);
            }

            double midZ = 14.0 + (this.figures.size() - 1) * 0.725;
            this.camera = new Vec3(17.15, this.floor + 1.35, midZ - 7.2);
            this.cameraYaw = 0.0F;
            this.cameraPitch = 6.0F;
            this.groupName = name;
            this.tick = 0;
            this.shotIndex = 0;
            this.spot = Vec3.ZERO;
            this.moving = false;
         });
         s.waitFor(name + "_drawn", ANY, 0.4F, 30.0F, mc -> this.figures.stream().allMatch(f -> CharacterRenderer.drawnTier(f.getId()) >= 0));
         s.action(name + "_sprint", ANY, 0.2F, (mc, a) -> {
            this.tick = 0;
            this.shotIndex = 0;
            this.spot = Vec3.ZERO;
            this.moving = true;
         });
         s.waitFor(name + "_shots", ANY, 0.0F, 20.0F, mc -> this.shotIndex >= 3);
         s.action(name + "_done", ANY, 0.1F, (mc, a) -> {
            this.moving = false;
            this.clearFigures(mc);
         });
      }

      s.check("no_render_failures", ANY, 0.2F, mc -> CharacterRenderer.stats().failures() == this.failuresBefore);
      s.action("restore_view", ANY, 0.2F, (mc, a) -> {
         this.moving = false;
         this.clearFigures(mc);
         mc.options.fov().set(this.savedFov);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
      });
      s.command("restore_mode", ANY, 0.2F, "gamemode creative @a");
      s.command("restore_look", ANY, 0.4F, "clover appearance reset @p");
      s.done(ANY, 0.8F);
   }

   private void onPreTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.moving && mc.level != null && !mc.isPaused() && !this.figures.isEmpty()) {
         if (this.shotIndex == 0 && this.tick == 28) {
            this.grab(mc, this.groupName + "_sprint_side.png");
            this.shotIndex = 1;
         } else if (this.shotIndex == 1 && this.tick == 38) {
            this.grab(mc, this.groupName + "_sprint_back.png");
            this.shotIndex = 2;
         } else if (this.shotIndex == 2 && this.tick == 48) {
            this.grab(mc, this.groupName + "_sprint_front.png");
            this.shotIndex = 3;
         }

         this.tick++;
         this.spot = this.spot.add(0.2806, 0.0, 0.0);
         float yaw = -90.0F;

         for (int i = 0; i < this.figures.size(); i++) {
            RemotePlayer f = this.figures.get(i);
            Vec3 at = new Vec3(16.5 + this.spot.x + i % 2 * 0.5, this.floor, 14.0 + i * 1.45);
            if (this.tick == 1) {
               f.snapTo(at.x, at.y, at.z, yaw, 0.0F);
               f.setYBodyRot(yaw);
               f.setYHeadRot(yaw);
            }

            f.moveOrInterpolateTo(at, yaw, 0.0F);
            f.lerpHeadTo(yaw, 3);
            f.setOnGround(true);
            f.setSprinting(true);
         }

         double midZ = 14.0 + (this.figures.size() - 1) * 0.725;
         Vec3 center = new Vec3(16.75 + this.spot.x, this.floor + 1.0, midZ);
         if (this.shotIndex == 0) {
            this.camera = center.add(0.4, 0.35, -7.2);
            this.cameraYaw = 0.0F;
            this.cameraPitch = 6.0F;
         } else if (this.shotIndex == 1) {
            this.camera = center.add(-6.0, 2.8, -3.6);
            this.cameraYaw = -58.0F;
            this.cameraPitch = 24.0F;
         } else {
            this.camera = center.add(6.6, 0.8, -3.4);
            this.cameraYaw = 62.0F;
            this.cameraPitch = 8.0F;
         }
      }
   }

   private void onPostTick(Post event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (!this.figures.isEmpty() && player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.setPos(this.camera);
         player.setYRot(this.cameraYaw);
         player.setXRot(this.cameraPitch);
         player.setOldPosAndRot();
      }
   }

   private void grab(Minecraft mc, String file) {
      Screenshot.grab(this.script.output().toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
   }

   private static RemotePlayer spawnRemote(Minecraft mc, String look) {
      try {
         RemotePlayer player = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), look));
         Method sync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
         sync.setAccessible(true);
         sync.invoke(null, new AppearanceSyncPayload(player.getUUID(), NpcLooks.get(look).appearance()), null);
         player.setId(nextId++);
         player.snapTo(16.5, -60.0, 16.5, -90.0F, 0.0F);
         mc.level.addEntity(player);
         return player;
      } catch (ReflectiveOperationException var4) {
         throw new IllegalStateException(var4);
      }
   }

   private void clearFigures(Minecraft mc) {
      if (mc.level != null) {
         this.figures.forEach(f -> mc.level.removeEntity(f.getId(), RemovalReason.DISCARDED));
      }

      this.figures.clear();
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
