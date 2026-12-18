package com.blockclover.client.qa.scenario;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.blockclover.worldgen.map.TomeDungeonsMapMigrationHelper;
import com.google.common.collect.UnmodifiableIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class TomeDungeonsMapScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<TomeDungeonsMapScenario.View> VIEWS = List.of(
      new TomeDungeonsMapScenario.View("vault_entrance", new Vec3(-20.0, 113.8, -242.0), new Vec3(-20.0, 113.5, -260.0), 68),
      new TomeDungeonsMapScenario.View("vault_r1_antechamber", new Vec3(-19.5, 99.5, -273.5), new Vec3(-19.5, 100.8, -281.5), 76),
      new TomeDungeonsMapScenario.View("vault_r2_scriptorium", new Vec3(-20.0, 95.0, -291.0), new Vec3(-20.0, 96.0, -303.0), 74),
      new TomeDungeonsMapScenario.View("vault_r3_vows_hall", new Vec3(-20.0, 92.0, -310.0), new Vec3(-20.0, 91.5, -321.0), 74),
      new TomeDungeonsMapScenario.View("vault_r4_cistern", new Vec3(-20.0, 88.5, -327.0), new Vec3(-22.0, 87.0, -338.0), 74),
      new TomeDungeonsMapScenario.View("vault_r5_chained_stair", new Vec3(-20.0, 84.0, -344.0), new Vec3(-20.0, 79.0, -358.0), 72),
      new TomeDungeonsMapScenario.View("vault_r5_abyss", new Vec3(-23.8, 81.2, -348.5), new Vec3(-28.5, 70.0, -350.5), 76),
      new TomeDungeonsMapScenario.View("vault_r6_rotunda", new Vec3(-20.0, 79.0, -358.0), new Vec3(-20.0, 80.5, -378.0), 74),
      new TomeDungeonsMapScenario.View("vault_r6_lecterns", new Vec3(-19.5, 80.2, -366.5), new Vec3(-19.5, 78.2, -376.0), 72),
      new TomeDungeonsMapScenario.View("kiln_entrance", new Vec3(168.0, 105.0, 244.0), new Vec3(168.0, 106.0, 265.0), 68),
      new TomeDungeonsMapScenario.View("kiln_interior", new Vec3(168.0, 90.5, 273.0), new Vec3(168.0, 88.5, 315.0), 74),
      new TomeDungeonsMapScenario.View("kiln_heart", new Vec3(168.0, 86.0, 311.0), new Vec3(168.0, 86.0, 328.0), 74),
      new TomeDungeonsMapScenario.View("belfry_entrance", new Vec3(-232.0, 102.5, -205.0), new Vec3(-232.0, 109.5, -229.0), 68),
      new TomeDungeonsMapScenario.View("belfry_r1_gears", new Vec3(-232.0, 100.8, -236.0), new Vec3(-232.0, 103.5, -245.5), 76),
      new TomeDungeonsMapScenario.View("belfry_r2_gallery", new Vec3(-237.5, 114.8, -238.5), new Vec3(-230.0, 115.5, -243.0), 74),
      new TomeDungeonsMapScenario.View("belfry_r3_loft", new Vec3(-232.0, 129.2, -236.5), new Vec3(-232.0, 134.5, -245.5), 76)
   );
   private TomeDungeonsMapMigrationHelper.StagedAll staged;

   @Override
   public String description() {
      return "Old-save map update for all 3 dungeons, player-build protection, relics-off shut door, and real-light interior/abyss captures";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("in_world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20);
      script.action("setup_and_models", GAME, 0.5F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         mc.options.renderDistance().set(10);
         mc.options.broadcastOptions();
         ClientAudit.Script.runCommand(mc, "gamerule random_tick_speed 0");
         ClientAudit.Script.runCommand(mc, "time set noon");
         ClientAudit.Script.runCommand(mc, "weather clear");
         HageQa.onServer(mc, p -> {
            p.removeAllEffects();
            ServerLevel hage = HageQa.hage(p);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(hage, 0.5, 78.0, 0.5, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         checkTomeModels(mc, s);
      });
      script.action("stage_old_save_v28", GAME, 1.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         this.staged = TomeDungeonsMapMigrationHelper.stage(HageQa.hage(p));
         s.log("Staged 3 untouched pre-v29 dungeon chunks + 1 pre-v29 ramp chunk with player-built blocks");
         return null;
      }));
      script.waitFor("wait_old_save_migration", GAME, 0.0F, 120.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> TomeDungeonsMapMigrationHelper.allReady(HageQa.hage(p), this.staged));
         } catch (Exception var3x) {
            throw new IllegalStateException(var3x);
         }
      });
      script.action(
         "verify_old_save_and_player_builds",
         GAME,
         0.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = HageQa.hage(p);

               for (TomeDungeonsMapMigrationHelper.StagedDungeon d : this.staged.dungeons()) {
                  BlockState actual = level.getBlockState(d.checkPos());
                  boolean arrived = actual.equals(d.expectedAfter());
                  HageQa.result(
                     s,
                     "old_save_" + d.label() + "_arrived",
                     arrived,
                     "at " + d.checkPos().toShortString() + " got " + actual + ", wanted " + d.expectedAfter()
                  );
               }

               TomeDungeonsMapMigrationHelper.StagedPlayerBuild pb = this.staged.playerBuild();
               BlockState rampActual = level.getBlockState(pb.terrainCheckPos());
               boolean rampUpgraded = rampActual.equals(pb.terrainExpectedAfter());
               boolean protKept = level.getBlockState(pb.protectedPlayerPos()).is(Blocks.EMERALD_BLOCK);
               boolean untrackedKept = level.getBlockState(pb.untrackedPlayerPos()).is(Blocks.DIAMOND_BLOCK);
               HageQa.result(
                  s,
                  "old_save_ramp_upgraded_around_player_builds",
                  rampUpgraded,
                  "at " + pb.terrainCheckPos().toShortString() + " got " + rampActual + ", wanted " + pb.terrainExpectedAfter()
               );
               HageQa.result(
                  s, "old_save_player_blocks_kept", protKept && untrackedKept, "protected emerald=" + protKept + ", untracked diamond=" + untrackedKept
               );
               CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(level);
               HageQa.result(s, "old_save_zero_failed_chunks", metrics.failed() == 0, "metrics=" + metrics);
               TomeDungeonsMapMigrationHelper.cleanup(level, this.staged);
               return null;
            }
         )
      );
      script.action("relics_off_approach_vault_door", GAME, 1.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         RelicSwitch.qaForceOff(true);
         ServerLevel hage = HageQa.hage(p);
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.teleportTo(hage, -19.5, 98.0, -270.6, Set.of(), 180.0F, 0.0F, true);
         return null;
      }));
      script.waitFor("relics_off_soft_wall", GAME, 0.0F, 15.0F, mc -> ClientFightGroups.softWallCount() >= 1);
      script.action("relics_off_walk_into_door", GAME, 0.5F, (mc, s) -> mc.options.keyUp.setDown(true));
      script.capture("tome_relics_off_shut_door", GAME, 1.2F);
      script.action("relics_off_stop_walk", GAME, 1.8F, (mc, s) -> mc.options.keyUp.setDown(false));
      script.action("relics_off_verify_shut", GAME, 2.2F, (mc, s) -> {
         boolean toast = QuestHud.hasLiveToastKind("blocked");
         String why = HageQa.onServer(mc, p -> {
            boolean noRun = RelicRunService.runOf(p.getUUID()) == null;
            boolean stayedOutside = p.getZ() > -272.0;
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(HageQa.hage(p), -20.0, 113.8, -242.0, Set.of(), 180.0F, 0.0F, true);
            RelicSwitch.qaForceOff(false);
            if (!noRun) {
               return "a relic run started while relics switch was off";
            } else {
               return !stayedOutside ? "player passed shut door: z=" + p.getZ() : null;
            }
         });
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         HageQa.result(s, "relics_off_door_stays_shut", why == null, why == null ? "held outside with no run" : why);
         HageQa.result(s, "relics_off_entrance_notice", toast, "blocked notice toast shown=" + toast);
      });
      script.action("hide_hud_for_captures", ANY, 2.5F, (mc, s) -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            p.removeAllEffects();
            return null;
         });
      });

      for (TomeDungeonsMapScenario.View view : VIEWS) {
         KikkaCityScenario.visit(script, view.name, view.eye, view.look, view.fov, 5);
         if (view.name.equals("vault_r5_abyss")) {
            script.action(
               "check_vault_r5_abyss_real_light",
               GAME,
               0.5F,
               (mc, s) -> HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = HageQa.hage(p);
                     int minBlock = 15;
                     int maxBlock = 0;
                     int maxSky = 0;
                     int zeroCells = 0;
                     int totalCells = 0;

                     for (int x = -31; x <= -9; x += 2) {
                        for (int z = -353; z <= -345; z += 2) {
                           BlockPos pos = new BlockPos(x, 70, z);
                           if (level.getBlockState(pos).isAir()) {
                              int bl = level.getBrightness(LightLayer.BLOCK, pos);
                              int sl = level.getBrightness(LightLayer.SKY, pos);
                              minBlock = Math.min(minBlock, bl);
                              maxBlock = Math.max(maxBlock, bl);
                              maxSky = Math.max(maxSky, sl);
                              if (bl == 0 && sl == 0) {
                                 zeroCells++;
                              }

                              totalCells++;
                           }
                        }
                     }

                     boolean darkAbyss = totalCells > 0 && maxSky == 0 && minBlock == 0 && maxBlock <= 4 && zeroCells * 2 >= totalCells;
                     HageQa.result(
                        s,
                        "vault_r5_abyss_dark_light_engine",
                        darkAbyss,
                        "abyss floor y=70: zeroLightCells="
                           + zeroCells
                           + "/"
                           + totalCells
                           + " minBlock="
                           + minBlock
                           + " maxBlock="
                           + maxBlock
                           + " maxSky="
                           + maxSky
                     );
                     return null;
                  }
               )
            );
         }

         script.capture("tome_" + view.name, GAME, 1.0F);
      }

      script.action("cleanup_and_restore", GAME, 1.3F, (mc, s) -> {
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            RelicSwitch.qaForceOff(false);
            ServerLevel overworld = p.level().getServer().overworld();
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(overworld, 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
      });
      script.done(GAME, 2.0F);
   }

   private static void checkTomeModels(Minecraft mc, ClientAudit.Script script) {
      BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
      ArrayList<BlockStateModelPart> parts = new ArrayList<>();
      ArrayList<String> bad = new ArrayList<>();
      int checked = 0;
      Direction[] faces = new Direction[]{null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

      for (Entry<String, DeferredBlock<Block>> entry : CloverBlocks.BY_ID.entrySet()) {
         if (entry.getKey().startsWith("tome_")) {
            UnmodifiableIterator var9 = ((Block)entry.getValue().get()).getStateDefinition().getPossibleStates().iterator();

            while (var9.hasNext()) {
               BlockState state = (BlockState)var9.next();
               if (!(state.getBlock() instanceof WallBlock)
                  || (Boolean)state.getValue(WallBlock.UP)
                  || state.getValue(WallBlock.NORTH) != WallSide.NONE
                  || state.getValue(WallBlock.SOUTH) != WallSide.NONE
                  || state.getValue(WallBlock.EAST) != WallSide.NONE
                  || state.getValue(WallBlock.WEST) != WallSide.NONE) {
                  checked++;
                  parts.clear();
                  models.get(state).collectParts(BlockAndTintGetter.EMPTY, BlockPos.ZERO, state, RandomSource.create(1L), parts);
                  boolean visible = false;
                  boolean missing = false;

                  for (BlockStateModelPart part : parts) {
                     for (Direction face : faces) {
                        for (BakedQuad quad : part.getQuads(face)) {
                           visible = true;
                           if (quad.materialInfo().sprite().contents().name().getPath().equals("missingno")) {
                              missing = true;
                           }
                        }
                     }
                  }

                  if (!visible || missing) {
                     bad.add(state.toString());
                  }
               }
            }
         }
      }

      HageQa.result(
         script,
         "all_tome_ruins_models",
         checked > 0 && bad.isEmpty(),
         checked + " states; missing geometry/art=" + bad.size() + " " + bad.stream().limit(6L).toList()
      );
   }

   private record View(String name, Vec3 eye, Vec3 look, int fov) {
   }
}
