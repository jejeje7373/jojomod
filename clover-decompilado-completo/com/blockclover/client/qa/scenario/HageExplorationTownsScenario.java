package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.TownResidentsData;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class HageExplorationTownsScenario implements ClientQaScenario {
   private static final float EYE = 1.62F;
   private int savedFov = 70;
   private int savedRd = 12;
   private double savedFovEffect = 1.0;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;

   @Override
   public String description() {
      return "Native verification and captures for Hage exploration sites and roaming-resident town routes across all 5 playable towns";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("setup", game, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedRd = (Integer)mc.options.renderDistance().get();
         this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
         HageQa.onServer(mc, player -> {
            this.savedLevel = player.level().dimension();
            this.savedPos = player.position();
            this.savedMode = player.gameMode();
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 900);
         mc.options.fovEffectScale().set(0.0);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("clear_weather", game, 0.9F, "weather clear");
      visitLook(script, "site_tower_lookout", new Vec3(39.5, 79.62, -73.5), new Vec3(28.0, 77.5, -74.0), 62, 10, 1.0F);
      script.action(
         "check_tower_lookout",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               BlockState fire = lvl.getBlockState(new BlockPos(29, 77, -74));
               Vec3 lookout = SiteGround.anchor("tower_road", "lookout_fire");
               Vec3 lookoutFloor = lookout == null ? null : SiteGround.near(lvl, lookout, 4);
               boolean ok = fire.is(Blocks.CAMPFIRE)
                  && (Boolean)fire.getValue(CampfireBlock.LIT)
                  && lvl.getBlockState(new BlockPos(27, 77, -77)).is(Blocks.CHEST)
                  && lvl.getBlockState(new BlockPos(30, 79, -77)).is(Blocks.LANTERN)
                  && lvl.getBlockState(new BlockPos(30, 77, -74)).isAir()
                  && lookout != null
                  && lookoutFloor != null
                  && lookoutFloor.distanceToSqr(lookout) < 1.0E-6
                  && checkStanding(lvl, SiteGround.anchor("tower_road", "caster"));
               HageQa.result(
                  s,
                  "site_tower_lookout_intact",
                  ok,
                  "fire=" + fire + ", lookoutFloor=" + lookoutFloor + ", caster=" + SiteGround.anchor("tower_road", "caster")
               );
               return null;
            }
         )
      );
      script.capture("site_tower_lookout", game, 0.8F);
      visitLook(script, "site_broken_fence", new Vec3(-76.5, 75.0, 61.5), new Vec3(-76.5, 73.5, 68.5), 62, 10, 1.2F);
      script.action(
         "check_broken_fence",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               Vec3 tracks = SiteGround.anchor("f_sv", "prowler_tracks");
               Vec3 tracksFloor = tracks == null ? null : SiteGround.near(lvl, tracks, 4);
               boolean breachOpen = lvl.getBlockState(new BlockPos(-77, 73, 68)).isAir()
                  && lvl.getBlockState(new BlockPos(-75, 75, 68)).is(Blocks.LANTERN)
                  && lvl.getBlockState(new BlockPos(-77, 73, 70)).isAir()
                  && tracks != null
                  && tracksFloor != null
                  && tracksFloor.distanceToSqr(tracks) < 1.0E-6
                  && checkStanding(lvl, SiteGround.anchor("f_sv", "broken_fence"))
                  && checkStanding(lvl, tracks);
               HageQa.result(s, "site_broken_fence_intact", breachOpen, "breach & lantern verified; tracksFloor=" + tracksFloor);
               return null;
            }
         )
      );
      script.capture("site_broken_fence", game, 0.8F);
      visitLook(script, "site_camp_ash", new Vec3(-291.5, 68.2, 12.0), new Vec3(-295.0, 66.5, 6.0), 62, 10, 1.2F);
      script.action(
         "check_camp_ash",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               BlockState ash = lvl.getBlockState(new BlockPos(-295, 66, 6));
               boolean ok = ash.is(Blocks.CAMPFIRE)
                  && !(Boolean)ash.getValue(CampfireBlock.LIT)
                  && "red_wool".equals(BuiltInRegistries.BLOCK.getKey(lvl.getBlockState(new BlockPos(-293, 68, 5)).getBlock()).getPath())
                  && checkStanding(lvl, SiteGround.anchor("bandit_camp", "trail_ash"));
               HageQa.result(s, "site_camp_ash_intact", ok, "ash=" + ash);
               return null;
            }
         )
      );
      script.capture("site_camp_ash", game, 0.8F);
      visitLook(script, "site_bandit_camp", new Vec3(-293.0, 70.6, -69.5), new Vec3(-301.5, 69.0, -86.5), 64, 10, 1.2F);
      script.action("check_bandit_camp_loot_stand", game, 0.4F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel lvl = HageQa.hage(player);
         Vec3 lootStand = SiteGround.anchor("bandit_camp", "loot_stand");
         Vec3 floor = lootStand == null ? null : SiteGround.near(lvl, lootStand, 4);
         boolean ok = lootStand != null && floor != null && lvl.getBlockState(new BlockPos(-298, 68, -94)).isAir() && floor.distanceToSqr(lootStand) < 1.0E-6;
         HageQa.result(s, "site_bandit_camp_loot_stand_ground", ok, "loot_stand=" + lootStand + ", SiteGround.near=" + floor);
         return null;
      }));
      script.capture("site_bandit_camp", game, 0.8F);
      visitLook(script, "site_boar_run_skull", new Vec3(-417.0, 57.5, 11.5), new Vec3(-400.0, 56.0, 20.0), 64, 12, 1.2F);
      script.action(
         "check_boar_run",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               boolean ok = lvl.getBlockState(new BlockPos(-403, 55, 22)).is(Blocks.SPRUCE_LOG)
                  && checkStanding(lvl, SiteGround.anchor("skull", "wallow"))
                  && checkStanding(lvl, SiteGround.anchor("skull", "boar_boss"))
                  && checkStanding(lvl, SiteGround.anchor("skull", "charge_west"));
               HageQa.result(s, "site_boar_run_intact", ok, "wallow & skull charge lane verified");
               return null;
            }
         )
      );
      script.capture("site_boar_run_skull", game, 0.8F);
      visitLook(script, "site_wolf_den_rib", new Vec3(-541.5, 57.4, 6.5), new Vec3(-552.5, 56.0, 5.5), 62, 12, 1.2F);
      script.action(
         "check_wolf_den",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               boolean ok = lvl.getBlockState(new BlockPos(-551, 55, 7)).is(Blocks.CHEST)
                  && lvl.getBlockState(new BlockPos(-551, 55, 8)).is(Blocks.BARREL)
                  && lvl.getBlockState(new BlockPos(-552, 56, 7)).is(Blocks.LANTERN)
                  && checkStanding(lvl, SiteGround.anchor("rib_edge", "dropped_pack"))
                  && checkStanding(lvl, SiteGround.anchor("rib_edge", "ridge_wolf"));
               HageQa.result(s, "site_wolf_den_intact", ok, "wolf den & dropped supply pack verified beneath ribcage");
               return null;
            }
         )
      );
      script.capture("site_wolf_den_rib", game, 0.8F);
      visitLook(script, "site_rib_sanctum", new Vec3(-614.0, 57.6, 16.5), new Vec3(-626.0, 56.0, 16.5), 62, 12, 1.2F);
      script.action(
         "check_rib_sanctum",
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               boolean ok = lvl.getBlockState(new BlockPos(-624, 57, 18)).is(Blocks.LANTERN)
                  && checkStanding(lvl, SiteGround.anchor("rib_forest", "boss_cairn"))
                  && checkStanding(lvl, SiteGround.anchor("rib_forest", "boss_spawn"));
               HageQa.result(s, "site_rib_sanctum_intact", ok, "deep ribcage boss cairn verified");
               return null;
            }
         )
      );
      script.capture("site_rib_sanctum", game, 0.8F);
      visitTown(script, "hage", new Vec3(-36.5, 75.5, 5.0), new Vec3(-2.0, 74.5, 3.0), 62, 10);
      visitTown(script, "millers_hamlet", new Vec3(1382.5, 96.5, 92.5), new Vec3(1408.0, 94.5, 86.0), 62, 10);
      visitTown(script, "upper_muster", new Vec3(1986.5, 137.5, 67.5), new Vec3(2005.0, 136.0, 65.5), 62, 10);
      visitTown(script, "kikka", new Vec3(2988.0, 127.5, -147.0), new Vec3(3045.0, 126.5, -147.0), 62, 10);
      visitTown(script, "saussy", new Vec3(932.0, 88.2, 2420.0), new Vec3(966.0, 86.8, 2420.0), 62, 10);
      visitTown(script, "royal_capital", new Vec3(4412.0, 427.0, -154.0), new Vec3(4475.0, 433.0, -149.0), 62, 12);
      script.action("restore", game, 1.2F, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         HageQa.onServer(mc, player -> {
            ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
            player.setGameMode(this.savedMode);
            return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         });
         mc.options.fov().set(this.savedFov);
         mc.options.renderDistance().set(this.savedRd);
         mc.options.broadcastOptions();
         mc.options.fovEffectScale().set(this.savedFovEffect);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.done(game, 2.0F);
   }

   private static void visitTown(ClientAudit.Script script, String townId, Vec3 eye, Vec3 target, int fov, int rd) {
      Class<?> game = ClientAudit.InGame.class;
      visitLook(script, "town_" + townId, eye, target, fov, rd, 1.2F);
      script.action(
         "check_town_" + townId,
         game,
         0.4F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel lvl = HageQa.hage(player);
               TownResidentsData.Town town = TownResidentsData.load().town(townId);
               int checked = 0;
               int passed = 0;
               StringBuilder bad = new StringBuilder();
               if (town != null) {
                  for (TownResidentsData.Place p : town.places()) {
                     if (lvl.hasChunk(p.at().getX() >> 4, p.at().getZ() >> 4)) {
                        checked++;
                        if (checkStanding(lvl, Vec3.atBottomCenterOf(p.at()))) {
                           passed++;
                        } else {
                           bad.append(p.id()).append('@').append(p.at().toShortString()).append(';');
                        }
                     }
                  }

                  for (TownResidentsData.Route r : town.routes()) {
                     for (TownResidentsData.Stop st : r.stops()) {
                        if (lvl.hasChunk(st.at().getX() >> 4, st.at().getZ() >> 4)) {
                           checked++;
                           if (checkStanding(lvl, Vec3.atBottomCenterOf(st.at()))) {
                              passed++;
                           } else {
                              bad.append(r.id()).append('@').append(st.at().toShortString()).append(';');
                           }
                        }
                     }
                  }
               }

               HageQa.result(
                  s,
                  "town_residents_" + townId,
                  checked >= 3 && passed == checked,
                  passed + "/" + checked + " loaded resident stops safe" + (bad.isEmpty() ? "" : " bad=" + bad)
               );
               return null;
            }
         )
      );
      script.capture("town_" + townId, game, 0.8F);
   }

   private static boolean checkStanding(ServerLevel lvl, Vec3 at) {
      if (at == null) {
         return false;
      } else {
         BlockPos feet = BlockPos.containing(at);
         BlockPos below = feet.below();
         if (lvl.getBlockState(below).getCollisionShape(lvl, below).isEmpty() && lvl.getBlockState(feet).getCollisionShape(lvl, feet).isEmpty()) {
            return false;
         } else if (lvl.getFluidState(below).isEmpty() && lvl.getFluidState(feet).isEmpty() && lvl.getFluidState(feet.above()).isEmpty()) {
            double floorY = lvl.getBlockState(feet).getCollisionShape(lvl, feet).isEmpty()
               ? below.getY() + lvl.getBlockState(below).getCollisionShape(lvl, below).max(Axis.Y)
               : feet.getY() + lvl.getBlockState(feet).getCollisionShape(lvl, feet).max(Axis.Y);
            AABB box = new AABB(at.x - 0.28, floorY + 0.02, at.z - 0.28, at.x + 0.28, floorY + 1.8, at.z + 0.28);
            return lvl.noCollision(box);
         } else {
            return false;
         }
      }
   }

   private static void visitLook(ClientAudit.Script script, String name, Vec3 eye, Vec3 target, int fov, int rd, float startAt) {
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      Class<?> game = ClientAudit.InGame.class;
      script.action("go_" + name, game, startAt, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set noon");
         mc.options.fov().set(fov);
         mc.options.renderDistance().set(rd);
         mc.options.broadcastOptions();
         HageQa.teleport(mc, eye.x, eye.y - 1.62F, eye.z, yaw, pitch, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + name, game, startAt + 0.4F, 90.0F, HageQa.settled(eye.x, eye.z, Math.max(4, rd - 3)));
   }
}
