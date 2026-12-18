package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.map.TomeDungeonPathsMigration;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class TomeDungeonPathsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<TomeDungeonPathsScenario.View> VIEWS = List.of(
      new TomeDungeonPathsScenario.View("vault_cut", new Vec3(-54.0, 104.0, -196.0), new Vec3(-23.0, 97.0, -228.0), 66),
      new TomeDungeonPathsScenario.View("vault_valley", new Vec3(-8.0, 93.0, -174.0), new Vec3(-20.0, 96.0, -226.0), 55),
      new TomeDungeonPathsScenario.View("kiln_valley", new Vec3(133.0, 94.0, 191.0), new Vec3(161.0, 94.0, 232.0), 54),
      new TomeDungeonPathsScenario.View("belfry_valley", new Vec3(-196.0, 95.0, -151.0), new Vec3(-231.0, 97.0, -202.0), 63)
   );
   private static final List<TomeDungeonPathsScenario.View> ARCH = List.of(
      new TomeDungeonPathsScenario.View("arch", new Vec3(-19.5, 79.0, -366.0), new Vec3(-19.5, 81.0, -354.0), 74)
   );
   private final boolean rotunda;
   private TomeDungeonPathsMigration migration;
   private boolean hiddenByTest;

   public TomeDungeonPathsScenario() {
      this(false);
   }

   private TomeDungeonPathsScenario(boolean rotunda) {
      this.rotunda = rotunda;
   }

   @Override
   public String description() {
      return this.rotunda
         ? "Reload v30 Vault wings with and without player edits, verify the v31 masonry, stairs and abyss"
         : "Reload the saved dec11-wip9 approaches, check the live terrain upgrade and six builder edits, and compare four daylight views";
   }

   @Override
   public long timeoutSeconds() {
      return 720L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      String source = this.rotunda ? "wip19" : "wip9";
      script.waitFor("world_ready", GAME, 0.0F, 90.0F, mc -> mc.player != null && mc.player.tickCount >= 20 && mc.getSingleplayerServer() != null);
      script.action("prepare_" + source, GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         mc.options.renderDistance().set(10);
         mc.options.broadcastOptions();
         this.hiddenByTest = !mc.gui.hud.isHidden();
         if (this.hiddenByTest) {
            mc.gui.hud.toggle();
         }

         ClientAudit.Script.runCommand(mc, "weather clear");
         HageQa.onServer(mc, player -> {
            player.removeAllEffects();
            player.setGameMode(GameType.SPECTATOR);
            this.migration = new TomeDungeonPathsMigration(HageQa.hage(player), this.rotunda);
            return null;
         });
      });
      waitOnServer(script, "reconstruct_" + source + "_terrain", 120, level -> this.migration.stageBatch(level));
      if (this.rotunda) {
         checkArch(script, false);
      }

      this.views(script, "before");
      script.action("save_" + source + "_and_leave_area", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
         player.teleportTo(player.level().getServer().overworld(), 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         audit.log(this.migration.stageBuildersAndRelease(HageQa.hage(player)));
         return null;
      }));
      this.reopen(script, source);
      if (this.rotunda) {
         script.action("verify_edits_and_stage_clean_v30", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
            audit.log(this.migration.verifyGuardsAndRewind(HageQa.hage(player)));
            return null;
         }));
         this.reopen(script, "clean_v30");
         checkArch(script, true);
      }

      script.action("compare_to_fresh_generation", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
         audit.log(this.migration.verify(HageQa.hage(player)));
         return null;
      }));
      this.views(script, "after");
      script.action("restore_player", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.CREATIVE);
         player.teleportTo(player.level().getServer().overworld(), 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      script.done(GAME, 1.0F);
   }

   private void reopen(ClientAudit.Script script, String source) {
      script.action("close_" + source + "_save", GAME, 0.0F, (mc, audit) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor(source + "_server_stopped", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "reopen_" + source + "_save", ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> mc.createWorldOpenFlows().openWorld("CloverQaFlat", () -> {})
      );
      script.waitFor(
         source + "_server_restarted", GAME, 0.0F, 120.0F, mc -> mc.getSingleplayerServer() != null && mc.player != null && mc.player.tickCount >= 10
      );
      waitOnServer(script, "check_saved_" + source + "_receipts", 90, level -> this.migration.checkSavedBatch(level));
      waitOnServer(script, "reload_saved_" + source + "_terrain", 120, level -> this.migration.reloadBatch(level));
      waitOnServer(script, "automatic_update_" + source, 360, level -> this.migration.ready(level));
   }

   private static void checkArch(ClientAudit.Script script, boolean repaired) {
      script.action(
         repaired ? "verify_closed_wings" : "reproduce_open_wings",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = HageQa.hage(player);

               for (int x = -23; x <= -17; x++) {
                  if (level.isEmptyBlock(new BlockPos(x, 75, -355)) || !(level.getBlockState(new BlockPos(x, 76, -354)).getBlock() instanceof StairBlock)) {
                     throw new IllegalStateException("Missing landing or stair at x=" + x);
                  }

                  for (int y = 76; y <= 82; y++) {
                     if (!level.isEmptyBlock(new BlockPos(x, y, -355))) {
                        throw new IllegalStateException("Gate blocked at x=" + x + " y=" + y);
                     }
                  }
               }

               for (int x : new int[]{-25, -15}) {
                  for (int yx = 76; yx <= 78; yx++) {
                     BlockPos side = new BlockPos(x, yx, -354);
                     BlockState state = level.getBlockState(side);
                     if (repaired ? !state.isCollisionShapeFullBlock(level, side) : !state.isAir()) {
                        throw new IllegalStateException("Unexpected wing at " + side + " " + state);
                     }
                  }

                  if (level.isEmptyBlock(new BlockPos(x, 69, -353))) {
                     throw new IllegalStateException("Missing abyss floor");
                  }

                  for (int yxx = 70; yxx <= 78; yxx++) {
                     if (!level.isEmptyBlock(new BlockPos(x, yxx, -353))) {
                        throw new IllegalStateException("Abyss filled at x=" + x + " y=" + yxx);
                     }
                  }
               }

               audit.log(
                  "Both walk-offs "
                     + (repaired ? "closed with solid stone" : "reproduced")
                     + " at x=-25,-15. Seven stair lanes, clear gate and drop to y=70 retained."
               );
               return null;
            }
         )
      );
   }

   private void views(ClientAudit.Script script, String phase) {
      for (TomeDungeonPathsScenario.View view : this.rotunda ? ARCH : VIEWS) {
         String label = (this.rotunda ? "rotunda_" : "paths_") + phase + "_" + view.name;
         KikkaCityScenario.visit(script, label, view.eye, view.target, view.fov, this.rotunda ? 3 : 6);
         script.action("daylight_" + label, GAME, 0.0F, (mc, audit) -> {
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            HageQa.personalHour(mc, 12);
         });
         script.capture(label, GAME, 1.0F);
      }
   }

   private static void waitOnServer(ClientAudit.Script script, String name, int seconds, Predicate<ServerLevel> done) {
      script.waitFor(name, GAME, 0.0F, seconds, mc -> {
         try {
            return HageQa.onServer(mc, player -> done.test(HageQa.hage(player)));
         } catch (Exception var4) {
            throw new IllegalStateException(name, var4);
         }
      });
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.hiddenByTest && mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      if (this.migration != null && mc.getSingleplayerServer() != null) {
         try {
            HageQa.onServer(mc, player -> {
               this.migration.cleanup(HageQa.hage(player));
               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Could not release dungeon path QA tickets", var3);
         }
      }
   }

   public static final class Rotunda extends TomeDungeonPathsScenario {
      public Rotunda() {
         super(true);
      }
   }

   private record View(String name, Vec3 eye, Vec3 target, int fov) {
   }
}
