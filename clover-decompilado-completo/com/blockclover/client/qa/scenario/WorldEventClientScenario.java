package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.worldevent.FieldBoundary;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.npc.CloverPerson;
import com.blockclover.worldevent.EventDispatch;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class WorldEventClientScenario implements ClientQaScenario {
   private static final Class<ClientAudit.AnyScreen> ANY = ClientAudit.AnyScreen.class;
   private final String role = System.getProperty("blockclover.qa.role");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private Key savedJoinKey;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 780L;
   }

   @Override
   public String description() {
      return "Public field events on a dedicated server";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("ready", ANY, 0.0F, 90.0F, mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
      script.action("connect", ANY, 0.0F, (mc, audit) -> connect(mc));
      this.waitFor(script, "base");
      script.action("base_view", ANY, 0.0F, (mc, audit) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.gui.setScreen(null);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      script.capture("base_first_person", ANY, 0.3F);
      script.action("base_shoulder", ANY, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.capture("base_right_shoulder", ANY, 0.3F);
      this.signal(script, "base_" + this.role);

      for (int round = 0; round < 4; round++) {
         this.waitFor(script, "join_" + round);
         script.waitFor("invited_" + round, ANY, 0.0F, 45.0F, mc -> FieldDispatchHud.current().member().equals("invite"));
         if (round == 1 && this.role.equals("A")) {
            script.action("rebind_join", ANY, 0.0F, (mc, audit) -> {
               KeyMapping mapping = joinKey(mc);
               this.savedJoinKey = mapping.getKey();
               mapping.setKey(Type.KEYSYM.getOrCreate(266));
               KeyMapping.resetMapping();
            });
            script.capture("rebound_join_keycap", ANY, 0.4F);
         }

         script.action("enlist_" + round, ANY, 0.0F, (mc, audit) -> {
            mc.gui.setScreen(null);
            if (this.role.equals("A")) {
               ClientAudit.Script.tapKey(mc, joinKey(mc));
            } else {
               mc.player.connection.sendCommand("cloverevent join");
            }
         });
         script.waitFor("enrolled_" + round, ANY, 0.0F, 30.0F, mc -> FieldDispatchHud.current().member().equals("joined"));
         if (round == 1 && this.role.equals("A")) {
            script.action("restore_join_key", ANY, 0.0F, (mc, audit) -> {
               joinKey(mc).setKey(this.savedJoinKey);
               KeyMapping.resetMapping();
            });
         }

         if (round == 0 && this.role.equals("B")) {
            script.action("leave_rally", ANY, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("cloverevent leave"));
            script.waitFor("dispatch_cleared", ANY, 0.0F, 15.0F, mc -> FieldDispatchHud.current().kind().isEmpty());
            script.action("rejoin_same_rally", ANY, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("cloverevent join"));
            script.waitFor("dispatch_restored", ANY, 0.0F, 15.0F, mc -> FieldDispatchHud.current().member().equals("joined"));
         }

         this.waitFor(script, "scene_" + round);
         if (round < 2) {
            script.action("look_at_raider_" + round, ANY, 0.0F, (mc, audit) -> aim(mc, false));
            script.capture("event_" + round + "_first_person", ANY, 0.35F);
            script.action("shoulder_" + round, ANY, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            script.capture("event_" + round + "_right_shoulder", ANY, 0.45F);
            if (this.role.equals("B")) {
               script.action("observer_angle_" + round, ANY, 0.0F, (mc, audit) -> aim(mc, false));
               script.capture("event_" + round + "_side", ANY, 0.35F);
               script.action("target_angle_" + round, ANY, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
               script.capture("event_" + round + "_target_view", ANY, 0.35F);
            }
         }

         this.signal(script, "scene_" + round + "_" + this.role);
         if (round == 0) {
            this.boundary(script);
         }

         if (round < 2) {
            this.waitFor(script, "crate_" + round);
            if (this.role.equals("A")) {
               script.waitFor("crate_visible_" + round, ANY, 0.0F, 30.0F, mc -> chest(mc, true) != null);
               script.action("face_crate_" + round, ANY, 0.0F, (mc, audit) -> aim(mc, true));
               script.capture("crate_" + round + "_owner", ANY, 0.35F);
            } else {
               script.check("private_crate_absent_" + round, ANY, 0.3F, mc -> chest(mc, false) == null);
               script.capture("crate_" + round + "_observer", ANY, 0.3F);
            }

            this.signal(script, "crate_" + round + "_" + this.role);
            if (this.role.equals("A")) {
               this.receipt(script, Integer.toString(round));
            }
         }
      }

      if (this.role.equals("B")) {
         script.waitFor("wait_for_reconnect", ANY, 0.0F, 220.0F, mc -> {
            if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return Files.exists(this.dir.resolve("reconnect")) && mc.level == null;
         });
         script.action("rejoin", ANY, 0.0F, (mc, audit) -> connect(mc));
         script.waitFor("offline_crate_stood", ANY, 0.0F, 120.0F, mc -> {
            if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return Files.exists(this.dir.resolve("offline_crate")) && chest(mc, true) != null;
         });
         script.action("face_offline_crate", ANY, 0.0F, (mc, audit) -> aim(mc, true));
         script.capture("crate_after_reconnect", ANY, 0.35F);
         this.signal(script, "offline_crate_B");
         this.receipt(script, "offline");
      }

      this.waitFor(script, "done");
      script.action("restore_camera", ANY, 0.0F, (mc, audit) -> CloverTaskCamera.setQaAllowFirstPerson(false));
      this.signal(script, "done_" + this.role);
      script.done(ANY, 0.1F);
   }

   private static void connect(Minecraft mc) {
      String host = System.getProperty("blockclover.qa.server");
      ConnectScreen.startConnecting(
         new TitleScreen(),
         mc,
         ServerAddress.parseString(host),
         new ServerData("Hage event QA", host, net.minecraft.client.multiplayer.ServerData.Type.OTHER),
         false,
         null
      );
   }

   private static KeyMapping joinKey(Minecraft mc) {
      return Arrays.stream(mc.options.keyMappings).filter(key -> key.getName().equals("worldevent.blockclover.key")).findFirst().orElseThrow();
   }

   private void boundary(ClientAudit.Script script) {
      this.waitFor(script, "boundary_gold");
      script.waitFor(
         "gold_boundary_under_canopy",
         ANY,
         0.0F,
         25.0F,
         mc -> {
            EventDispatch d = FieldDispatchHud.current();
            if (d.breach() == 0 && FieldBoundary.prepare(mc) != 0) {
               try {
                  return Math.abs(
                        FieldBoundary.sampledTop(d.center().getX() + 7, d.center().getZ())
                           - Integer.parseInt(Files.readString(this.dir.resolve("boundary_floor")))
                     )
                     < 0.1;
               } catch (IOException var4x) {
                  throw new IllegalStateException(var4x);
               }
            } else {
               return false;
            }
         }
      );
      BlockPos[] center = new BlockPos[1];
      script.action("face_point", ANY, 0.0F, (mc, audit) -> {
         center[0] = FieldDispatchHud.current().center();
         aimAtBoundary(mc, center[0]);
      });
      script.capture("point_gold_canopy", ANY, 0.45F);
      this.signal(script, "boundary_gold_" + this.role);
      if (this.role.equals("B")) {
         long[] lastTry = new long[]{0L};
         script.waitFor("leave_the_circle", ANY, 0.0F, 25.0F, mc -> {
            if (FieldDispatchHud.current().kind().isEmpty()) {
               return true;
            } else {
               long now = System.currentTimeMillis();
               if (mc.player != null && now - lastTry[0] >= 2200L) {
                  lastTry[0] = now;
                  mc.player.connection.sendCommand("cloverevent leave");
               }

               return false;
            }
         });
      }

      this.waitFor(script, "boundary_copper");
      script.waitFor(
         "boundary_enrollment_gate",
         ANY,
         0.0F,
         20.0F,
         mc -> this.role.equals("A") ? FieldDispatchHud.current().breach() > 0 && FieldBoundary.prepare(mc) > 0 : FieldBoundary.prepare(mc) == 0
      );
      script.action("breach_sightline", ANY, 0.0F, (mc, audit) -> aimAtBoundary(mc, center[0]));
      script.capture(this.role.equals("A") ? "point_copper_breach" : "point_same_site_bystander", ANY, 0.4F);
      this.signal(script, "boundary_copper_" + this.role);
      if (this.role.equals("B")) {
         long[] lastJoin = new long[]{0L};
         script.waitFor("return_to_the_circle", ANY, 0.0F, 15.0F, mc -> {
            if (FieldDispatchHud.current().member().equals("joined")) {
               return true;
            } else {
               long now = System.currentTimeMillis();
               if (mc.player != null && now - lastJoin[0] >= 2200L) {
                  lastJoin[0] = now;
                  mc.player.connection.sendCommand("cloverevent join");
               }

               return false;
            }
         });
      }
   }

   private static void aimAtBoundary(Minecraft mc, BlockPos center) {
      mc.gui.setScreen(null);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      Vec3 d = Vec3.atBottomCenterOf(center).subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
   }

   private void waitFor(ClientAudit.Script s, String file) {
      s.waitFor(file, ANY, 0.0F, 220.0F, mc -> Files.exists(this.dir.resolve(file)));
   }

   private void signal(ClientAudit.Script s, String file) {
      s.action(file, ANY, 0.0F, (mc, audit) -> {
         try {
            Files.writeString(this.dir.resolve(file), "ok");
         } catch (IOException var5) {
            throw new IllegalStateException(var5);
         }
      });
   }

   private void receipt(ClientAudit.Script script, String id) {
      this.waitFor(script, "opened_" + id);
      script.waitFor(
         "reward_receipt_" + id,
         ANY,
         0.0F,
         30.0F,
         mc -> {
            LootRevealScreen screen = LootRevealScreen.current();
            return screen != null
               && screen.showing()
               && !screen.guarded()
               && !screen.pieces().isEmpty()
               && screen.pieces().stream().allMatch(piece -> RoadTrinkets.of(mc.player).piece(piece.id()) != null);
         }
      );
      script.capture("event_spoils_" + id, LootRevealScreen.class, 0.2F);
      script.action("close_spoils_" + id, LootRevealScreen.class, 0.0F, (mc, audit) -> mc.gui.setScreen(null));
      this.signal(script, "receipt_" + id + "_" + this.role);
   }

   private static Entity chest(Minecraft mc, boolean closedOnly) {
      if (mc.level != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity chest && (!closedOnly || !chest.isOpen())) {
               return e;
            }
         }
      }

      return null;
   }

   private static void aim(Minecraft mc, boolean crate) {
      mc.gui.setScreen(null);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      Entity nearest = crate ? chest(mc, true) : null;
      if (!crate) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson person
               && (!FieldDispatchHud.current().kind().equals("witch_raid") || person.npcId().equals("event_witch"))
               && (nearest == null || e.distanceToSqr(mc.player) < nearest.distanceToSqr(mc.player))) {
               nearest = e;
            }
         }
      }

      if (nearest != null) {
         Vec3 d = nearest.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
         mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
      }
   }
}
