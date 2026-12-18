package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.google.common.collect.UnmodifiableIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public final class DemonSkullBushesScenario implements ClientQaScenario {
   private static final List<String> WALKTHROUGH_FOLIAGE = List.of(
      "hage_hawthorn",
      "demon_shrub_crown",
      "demon_vine_drape",
      "demon_root_curtain",
      "bulls_climbing_ivy",
      "bulls_footing_ivy",
      "rose_briar_cluster",
      "squad_hedge_bush"
   );
   private int savedFov = 70;
   private CloudStatus savedClouds = CloudStatus.FANCY;
   private int savedRd = 12;
   private double savedFovEffect = 1.0;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   private BlockPos walkBushPos;
   private double walkStartY;
   private double walkMinY;
   private double walkMaxY;
   private boolean enteredBush;
   private boolean passedBush;

   @Override
   public String description() {
      return "Demon Skull & Hage decorative bushes: Survival walk-through without step-up, preserved visuals, and Demon Skull quest-path safety";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 10;
      });
      script.action(
         "setup",
         game,
         0.8F,
         (mc, s) -> {
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            this.savedFov = (Integer)mc.options.fov().get();
            this.savedRd = (Integer)mc.options.renderDistance().get();
            this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
            this.savedClouds = (CloudStatus)mc.options.cloudStatus().get();
            HageQa.onServer(
               mc,
               player -> {
                  this.savedLevel = player.level().dimension();
                  this.savedPos = player.position();
                  this.savedMode = player.gameMode();
                  HageBaked baked = HageWorldgen.baked().getNow(null);
                  HageQa.result(
                     s, "baked_zero_unresolved_states", baked != null && baked.misses.isEmpty(), baked == null ? "baked null" : "unresolved=" + baked.misses
                  );
                  return null;
               }
            );
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 900);
            mc.options.fovEffectScale().set(0.0);
            mc.options.fov().set(68);
            mc.options.renderDistance().set(12);
            mc.options.broadcastOptions();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.command("clear_weather", game, 0.9F, "weather clear");
      script.command("noon_time", game, 1.0F, "time set noon");
      script.action("tp_skull_interior", game, 1.2F, (mc, s) -> HageQa.teleport(mc, -419.5, 55.0, 10.5, 90.0F, 12.0F, GameType.SURVIVAL));
      script.waitFor("settled_skull_interior", game, 0.5F, 180.0F, HageQa.settled(-419.5, 10.5, 7));
      script.action(
         "audit_skull_bushes_and_pick_target",
         game,
         1.0F,
         (mc, s) -> {
            checkAllWalkthroughBlockRegistrations(mc, s);
            checkLiveSkullBushesAndVisuals(mc, s);
            this.walkBushPos = findWalkableSkullBush(mc);
            HageQa.result(
               s,
               "found_skull_floor_hawthorn_bush",
               this.walkBushPos != null,
               this.walkBushPos == null ? "none found in skull cavern" : "bush at " + this.walkBushPos.toShortString()
            );
            if (this.walkBushPos != null) {
               double startX = this.walkBushPos.getX() + 2.5;
               double startY = this.walkBushPos.getY();
               double startZ = this.walkBushPos.getZ() + 0.5;
               this.walkStartY = startY;
               this.walkMinY = startY;
               this.walkMaxY = startY;
               this.enteredBush = false;
               this.passedBush = false;
               HageQa.teleport(mc, startX, startY, startZ, 90.0F, 22.0F, GameType.SURVIVAL);
            }
         }
      );
      script.waitFor(
         "settled_before_bush",
         game,
         0.5F,
         30.0F,
         mc -> mc.player != null && this.walkBushPos != null && Math.abs(mc.player.getX() - (this.walkBushPos.getX() + 2.5)) < 0.3 && mc.player.onGround()
      );
      script.capture("demon_skull_bush_before_walk", game, 0.8F);
      int[] stepInTicks = new int[]{0};
      script.action("start_walk_into_bush", game, 0.2F, (mc, s) -> {
         this.walkStartY = mc.player.getY();
         this.walkMinY = this.walkStartY;
         this.walkMaxY = this.walkStartY;
         stepInTicks[0] = 0;
         mc.options.keyUp.setDown(true);
      });
      script.waitFor("walk_into_bush", game, 0.05F, 15.0F, mc -> {
         if (mc.player != null && this.walkBushPos != null) {
            stepInTicks[0]++;
            double px = mc.player.getX();
            double py = mc.player.getY();
            double pz = mc.player.getZ();
            this.walkMinY = Math.min(this.walkMinY, py);
            this.walkMaxY = Math.max(this.walkMaxY, py);
            if ((int)Math.floor(px) == this.walkBushPos.getX() && (int)Math.floor(pz) == this.walkBushPos.getZ()) {
               this.enteredBush = true;
            }

            if (!(px <= this.walkBushPos.getX() + 0.55) && stepInTicks[0] < 40) {
               return false;
            } else {
               mc.options.keyUp.setDown(false);
               return true;
            }
         } else {
            return true;
         }
      });
      script.capture("demon_skull_bush_inside_walk", game, 0.6F);
      int[] stepOutTicks = new int[]{0};
      script.action("start_walk_through_bush", game, 0.2F, (mc, s) -> {
         stepOutTicks[0] = 0;
         mc.options.keyUp.setDown(true);
      });
      script.waitFor("walk_past_bush", game, 0.05F, 15.0F, mc -> {
         if (mc.player != null && this.walkBushPos != null) {
            stepOutTicks[0]++;
            double px = mc.player.getX();
            double py = mc.player.getY();
            double pz = mc.player.getZ();
            this.walkMinY = Math.min(this.walkMinY, py);
            this.walkMaxY = Math.max(this.walkMaxY, py);
            if ((int)Math.floor(px) == this.walkBushPos.getX() && (int)Math.floor(pz) == this.walkBushPos.getZ()) {
               this.enteredBush = true;
            }

            if (px <= this.walkBushPos.getX() - 1.1) {
               this.passedBush = true;
               mc.options.keyUp.setDown(false);
               return true;
            } else if (stepOutTicks[0] >= 50) {
               mc.options.keyUp.setDown(false);
               return true;
            } else {
               return false;
            }
         } else {
            return true;
         }
      });
      script.action(
         "verify_survival_bush_walkthrough",
         game,
         0.5F,
         (mc, s) -> {
            mc.options.keyUp.setDown(false);
            double rise = this.walkMaxY - this.walkStartY;
            double drop = this.walkStartY - this.walkMinY;
            boolean ok = this.enteredBush && this.passedBush && rise < 0.05 && drop < 0.05;
            HageQa.result(
               s,
               "survival_walk_straight_through_skull_bush",
               ok,
               String.format(
                  Locale.ROOT,
                  "bush=%s entered=%s passed=%s startY=%.3f minY=%.3f maxY=%.3f rise=%.4f finalX=%.2f",
                  this.walkBushPos != null ? this.walkBushPos.toShortString() : "null",
                  this.enteredBush,
                  this.passedBush,
                  this.walkStartY,
                  this.walkMinY,
                  this.walkMaxY,
                  rise,
                  mc.player.getX()
               )
            );
         }
      );
      script.capture("demon_skull_bush_after_walk", game, 0.6F);
      script.action("tp_quest_path_view", game, 0.8F, (mc, s) -> HageQa.teleport(mc, -419.5, 55.0, 10.5, -90.0F, -6.0F, GameType.SURVIVAL));
      script.waitFor("settled_quest_path", game, 0.5F, 60.0F, HageQa.settled(-419.5, 10.5, 6));
      script.action("verify_demon_skull_quest_path_and_sites", game, 0.8F, this::checkQuestPathAndSites);
      script.capture("demon_skull_quest_path_mouth", game, 0.8F);
      script.action("tp_tower_grounds_bushes", game, 0.8F, (mc, s) -> HageQa.teleport(mc, 259.5, 107.0, -212.5, -90.0F, 16.0F, GameType.SURVIVAL));
      script.waitFor("settled_tower_grounds", game, 0.5F, 120.0F, HageQa.settled(259.5, -212.5, 5));
      script.action("verify_tower_grounds_bushes", game, 0.8F, this::checkTowerGroundsBushes);
      script.capture("hage_tower_grounds_bushes", game, 0.8F);
      script.action("cleanup", game, 1.5F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         mc.options.cloudStatus().set(this.savedClouds);
         HageQa.onServer(mc, player -> {
            ServerLevel lvl = player.level().getServer().getLevel(this.savedLevel);
            if (lvl != null) {
               player.teleportTo(lvl, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
            }

            player.setGameMode(this.savedMode);
            return null;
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

   private static void checkAllWalkthroughBlockRegistrations(Minecraft mc, ClientAudit.Script s) {
      int passed = 0;
      List<String> failed = new ArrayList<>();

      for (String id : WALKTHROUGH_FOLIAGE) {
         Block block = (Block)CloverBlocks.BY_ID.get(id).get();
         boolean ok = true;
         UnmodifiableIterator var8 = block.getStateDefinition().getPossibleStates().iterator();

         while (var8.hasNext()) {
            BlockState state = (BlockState)var8.next();
            if (!state.getCollisionShape(mc.level, BlockPos.ZERO).isEmpty() || state.getShape(mc.level, BlockPos.ZERO).isEmpty() || state.canOcclude()) {
               ok = false;
               failed.add(id + ":" + state);
               break;
            }
         }

         if (ok) {
            passed++;
         }
      }

      HageQa.result(
         s,
         "all_8_decorative_foliage_walkthrough",
         passed == WALKTHROUGH_FOLIAGE.size(),
         passed + "/" + WALKTHROUGH_FOLIAGE.size() + (failed.isEmpty() ? "" : " failed=" + failed)
      );
   }

   private static void checkLiveSkullBushesAndVisuals(Minecraft mc, ClientAudit.Script s) {
      int hawthorn = 0;
      int shrub = 0;
      int roots = 0;
      int vines = 0;
      int solidHit = 0;
      int emptyQuads = 0;
      int emptyOutline = 0;

      for (BlockPos pos : BlockPos.betweenClosed(-495, 54, -60, -355, 95, 65)) {
         BlockState st = mc.level.getBlockState(pos);
         String path = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();

         boolean isTarget = switch (path) {
            case "hage_hawthorn" -> {
               hawthorn++;
               yield true;
            }
            case "demon_shrub_crown" -> {
               shrub++;
               yield true;
            }
            case "demon_root_curtain" -> {
               roots++;
               yield true;
            }
            case "demon_vine_drape" -> {
               vines++;
               yield true;
            }
            default -> false;
         };
         if (isTarget) {
            if (!st.getCollisionShape(mc.level, pos).isEmpty()) {
               solidHit++;
            }

            if (st.getShape(mc.level, pos).isEmpty()) {
               emptyOutline++;
            }

            if (hawthorn + shrub + roots + vines <= 40 && HageSurfaceQa.quads(mc, pos, null, true).isEmpty()) {
               emptyQuads++;
            }
         }
      }

      boolean ok = hawthorn >= 30 && shrub > 0 && roots > 0 && vines > 0 && solidHit == 0 && emptyOutline == 0 && emptyQuads == 0;
      HageQa.result(
         s,
         "live_demon_skull_bushes_walkthrough_and_rendered",
         ok,
         String.format(
            Locale.ROOT,
            "hawthorn=%d shrub=%d roots=%d vines=%d solidHit=%d emptyOutline=%d emptyQuads=%d",
            hawthorn,
            shrub,
            roots,
            vines,
            solidHit,
            emptyOutline,
            emptyQuads
         )
      );
   }

   private static BlockPos findWalkableSkullBush(Minecraft mc) {
      for (BlockPos pos : BlockPos.betweenClosed(-480, 55, -20, -390, 57, 50)) {
         BlockState st = mc.level.getBlockState(pos);
         if (BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath().equals("hage_hawthorn") && !HageSurfaceQa.quads(mc, pos, null, true).isEmpty()) {
            boolean corridorClear = true;
            int dx = -2;

            while (dx <= 2) {
               BlockPos feet = pos.offset(dx, 0, 0);
               BlockPos floor = feet.below();
               BlockPos head = feet.above();
               VoxelShape floorShape = mc.level.getBlockState(floor).getCollisionShape(mc.level, floor);
               if (!floorShape.isEmpty() && !(Math.abs(floorShape.max(Axis.Y) - 1.0) > 0.02)) {
                  if (mc.level.getBlockState(feet).getCollisionShape(mc.level, feet).isEmpty()
                     && mc.level.getBlockState(head).getCollisionShape(mc.level, head).isEmpty()) {
                     dx++;
                     continue;
                  }

                  corridorClear = false;
                  break;
               }

               corridorClear = false;
               break;
            }

            if (corridorClear) {
               return pos.immutable();
            }
         }
      }

      return null;
   }

   private void checkQuestPathAndSites(Minecraft mc, ClientAudit.Script s) throws Exception {
      double previous = 67.0;
      int walkable = 0;

      for (int x = -349; x >= -517; x--) {
         double top = 0.0;

         for (int y = 54; y <= 67; y++) {
            BlockPos pos = new BlockPos(x, y, 10);
            VoxelShape shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
            if (!shape.isEmpty()) {
               top = y + shape.max(Axis.Y);
            }
         }

         BlockPos feet = BlockPos.containing(x, Math.ceil(top), 10.0);
         if (top > 0.0
            && Math.abs(top - previous) <= 0.51
            && mc.level.getBlockState(feet).getCollisionShape(mc.level, feet).isEmpty()
            && mc.level.getBlockState(feet.above()).getCollisionShape(mc.level, feet.above()).isEmpty()) {
            walkable++;
         }

         previous = top;
      }

      HageQa.result(s, "quest_path_continuous_mouth_to_neck_169", walkable == 169, walkable + "/169 supported walkable columns with headroom");
      String detail = HageQa.onServer(mc, player -> {
         ServerLevel hage = HageQa.hage(player);

         for (int[] c : new int[][]{{-419, 10}, {-528, 5}, {-560, 30}}) {
            for (int dcx = -1; dcx <= 1; dcx++) {
               for (int dcz = -1; dcz <= 1; dcz++) {
                  hage.getChunk((c[0] >> 4) + dcx, (c[1] >> 4) + dcz);
               }
            }
         }

         List<String> summary = new ArrayList<>();

         for (String site : List.of("skull", "rib_edge", "rib_forest")) {
            Vec3 at = SiteGround.place(hage, site);
            if (at == null) {
               return "MISSING:" + site;
            }

            BlockPos floor = BlockPos.containing(at.x, at.y - 0.1, at.z);
            if (hage.getBlockState(floor).getCollisionShape(hage, floor).isEmpty()) {
               return "UNSUPPORTED_FLOOR:" + site + "@" + floor.toShortString();
            }

            Vec3 safe = SiteGround.near(hage, at);
            if (safe == null) {
               return "NO_SAFE_GROUND:" + site;
            }

            summary.add(site + "=" + String.format(Locale.ROOT, "(%.1f,%.1f,%.1f)", safe.x, safe.y, safe.z));
         }

         for (String anchor : List.of("boar_start", "boar_charge_end", "boar_retreat", "wallow", "boar_boss")) {
            Vec3 a = SiteGround.anchor("skull", anchor);
            if (a == null) {
               return "MISSING_ANCHOR:" + anchor;
            }

            Vec3 safe = SiteGround.near(hage, a);
            if (safe == null) {
               return "UNSAFE_ANCHOR:" + anchor;
            }
         }

         return "OK:" + String.join(" ", summary) + " +5 skull anchors";
      });
      HageQa.result(s, "demon_skull_and_ribcage_quest_sites_safe", detail.startsWith("OK:"), detail);
   }

   private void checkTowerGroundsBushes(Minecraft mc, ClientAudit.Script s) {
      int found = 0;
      int solidHit = 0;
      int emptyQuads = 0;

      for (BlockPos pos : BlockPos.betweenClosed(245, 105, -230, 275, 112, -195)) {
         BlockState st = mc.level.getBlockState(pos);
         if (BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath().equals("hage_hawthorn")) {
            found++;
            if (!st.getCollisionShape(mc.level, pos).isEmpty()) {
               solidHit++;
            }

            if (found <= 20 && HageSurfaceQa.quads(mc, pos, null, true).isEmpty()) {
               emptyQuads++;
            }
         }
      }

      HageQa.result(
         s,
         "hage_tower_grounds_hawthorn_walkthrough",
         found >= 10 && solidHit == 0 && emptyQuads == 0,
         "found=" + found + " solidHit=" + solidHit + " emptyQuads=" + emptyQuads
      );
   }
}
