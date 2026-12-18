package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.DungeonPropRenderer;
import com.blockclover.client.relic.TomeLecterns;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.quest.QuestQa;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.worldgen.HageWorld;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class DungeonPropsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Map<BlockPos, BlockState> lit = new LinkedHashMap<>();
   @Nullable
   private CameraType savedCamera;

   @Override
   public String description() {
      return "Tome dungeon props: drawn at their marks, LOD switch, culling, lectern empties when its tome is taken";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   private void view(ClientAudit.Script s, String name, Vec3 eye, Vec3 at, int... box) {
      s.action("to_" + name, ANY, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
         if (box.length != 0) {
            BlockState light = (BlockState)Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);

            for (BlockPos c : BlockPos.betweenClosed(box[0], box[1], box[2], box[3], box[4], box[5])) {
               level.getChunkAt(c);
               BlockState prev = level.getBlockState(c);
               if (prev.isAir() && level.setBlock(c, light, 2)) {
                  this.lit.putIfAbsent(c.immutable(), prev);
               }
            }
         }

         level.getChunkAt(BlockPos.containing(at));
         p.teleportTo(level, eye.x, eye.y, eye.z, Set.of(), 0.0F, 0.0F, true);
         p.lookAt(Anchor.EYES, at);
         return null;
      }));
   }

   private static void shot(ClientAudit.Script s, String name, float at) {
      s.action("close_" + name, ANY, at, (mc, audit) -> mc.gui.setScreen(null));
      s.capture(name, GAME, 0.2F);
   }

   private static Predicate<Minecraft> drawn(String... keys) {
      return mc -> DungeonPropRenderer.lastDrawn().containsAll(Set.of(keys));
   }

   private static void expect(ClientAudit.Script s, String name, float max, Predicate<Minecraft> ok) {
      s.waitFor(name + "_wait", ANY, 0.0F, max, ok);
      s.action(name, ANY, 0.0F, (mc, audit) -> HageQa.result(s, name, ok.test(mc), "drawn=" + DungeonPropRenderer.lastDrawn()));
   }

   private int undoStagedLights(Minecraft mc) throws Exception {
      if (this.lit.isEmpty()) {
         return 0;
      } else {
         IntegratedServer server = mc.getSingleplayerServer();
         if (server == null) {
            this.lit.clear();
            return 0;
         } else {
            return HageQa.onServer(mc, p -> {
               ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
               int remaining = 0;

               for (Entry<BlockPos, BlockState> entry : this.lit.entrySet()) {
                  BlockPos c = entry.getKey();
                  level.getChunkAt(c);
                  if (level.getBlockState(c).is(Blocks.LIGHT)) {
                     level.setBlock(c, entry.getValue(), 3);
                  }

                  if (level.getBlockState(c).is(Blocks.LIGHT)) {
                     remaining++;
                  }
               }

               this.lit.clear();
               return remaining;
            });
         }
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.savedCamera != null) {
         mc.options.setCameraType(this.savedCamera);
         this.savedCamera = null;
      }

      try {
         this.undoStagedLights(mc);
      } catch (Exception var3) {
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor(
         "in_world",
         ANY,
         0.0F,
         60.0F,
         mc -> mc.player != null && mc.player.tickCount >= 20 && (mc.gui.screen() == null || mc.gui.screen() instanceof RelicChoiceScreen)
      );
      s.action("fresh", ClientAudit.InLevel.class, 0.0F, (mc, audit) -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         this.lit.clear();
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            QuestQa.goTo(p, "lane");
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            RelicService.set(p, RelicState.EMPTY);
            return null;
         });
      });
      s.action("anchor_api", GAME, 0.1F, (mc, audit) -> {
         Vec3 a = TomeLecterns.anchor("tome_binding");
         HageQa.result(s, "anchor_api", a != null && a.distanceTo(new Vec3(-13.5, 79.1038, -375.625)) < 0.001, "anchor=" + a);
      });
      this.view(s, "keepers", new Vec3(-19.5, 99.62, -269.7), new Vec3(-19.5, 102.4, -281.0), -30, 98, -285, -9, 110, -264);
      expect(s, "keepers_near_tier", 10.0F, drawn("keeper_statue_reversal#0", "keeper_statue_confinement#0", "keeper_statue_binding#0"));
      shot(s, "props_01_keepers", 0.3F);
      this.view(s, "keepers_far", new Vec3(-19.5, 102.0, -228.0), new Vec3(-19.5, 102.0, -281.0), -22, 99, -263, -17, 104, -226);
      expect(s, "keepers_far_tier", 10.0F, drawn("keeper_statue_reversal#1", "keeper_statue_confinement#1", "keeper_statue_binding#1"));
      shot(s, "props_02_keepers_far", 0.3F);
      this.view(s, "keepers_behind", new Vec3(-19.5, 99.62, -269.7), new Vec3(-19.5, 100.0, -250.0), -30, 98, -285, -9, 110, -264);
      expect(s, "keepers_culled", 10.0F, mc -> DungeonPropRenderer.lastDrawn().stream().noneMatch(k -> k.startsWith("keeper_")));
      this.view(s, "lecterns", new Vec3(-19.5, 80.6, -367.5), new Vec3(-19.5, 78.2, -375.5), -29, 77, -378, -10, 84, -364);
      expect(
         s,
         "lecterns_with_tomes",
         10.0F,
         drawn(
            "vault_tome_lectern_reversal#0",
            "vault_tome_lectern_confinement#0",
            "vault_tome_lectern_binding#0",
            "tome:tome_reversal",
            "tome:tome_confinement",
            "tome:tome_binding"
         )
      );
      shot(s, "props_03_lecterns", 0.3F);
      s.action("take_binding", ANY, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         RelicService.set(p, RelicState.EMPTY.grantTome("tome_binding"));
         return null;
      }));
      expect(
         s,
         "taken_lectern_empty",
         10.0F,
         mc -> TomeLecterns.taken("tome_binding")
            && !DungeonPropRenderer.lastDrawn().contains("tome:tome_binding")
            && drawn("vault_tome_lectern_binding#0", "tome:tome_reversal").test(mc)
      );
      shot(s, "props_04_lectern_taken", 0.3F);
      this.view(s, "belfry_wheels", new Vec3(-231.5, 103.5, -239.5), new Vec3(-223.5, 102.5, -240.5), -242, 98, -247, -222, 108, -234);
      expect(s, "belfry_wheels_drawn", 10.0F, drawn("belfry_wheel_5#0", "belfry_pinion_3#0"));
      shot(s, "props_05_belfry_wheels", 0.3F);
      this.view(s, "belfry_west_wheel", new Vec3(-232.5, 102.5, -243.5), new Vec3(-239.5, 101.5, -243.5), -242, 98, -247, -222, 108, -234);
      expect(s, "belfry_west_wheel_drawn", 10.0F, drawn("belfry_wheel_7#0"));
      shot(s, "props_06_belfry_west_wheel", 0.3F);
      Vec3 playtest = new Vec3(-15.5, 91.1, -333.5);
      this.view(s, "cistern", playtest, new Vec3(-28.5, 92.0, -335.5));
      s.waitFor("cistern_loaded", ANY, 0.0F, 40.0F, HageQa.settled(playtest.x, playtest.z, 2));
      expect(s, "cistern_roots_drawn", 10.0F, drawn("vault_cistern_roots#0"));
      s.action(
         "cistern_root_blocks",
         ANY,
         0.0F,
         (mc, audit) -> {
            int fences = 0;
            int curtains = 0;

            for (BlockPos pos : BlockPos.betweenClosed(-32, 87, -340, -26, 99, -333)) {
               Block block = mc.level.getBlockState(pos).getBlock();
               String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
               if (path.endsWith("_fence")) {
                  fences++;
               }

               if (path.equals("demon_root_curtain") || path.equals("hanging_roots")) {
                  curtains++;
               }
            }

            BlockState footing = mc.level.getBlockState(new BlockPos(-29, 86, -337));
            HageQa.result(
               audit,
               "cistern_root_blocks",
               fences == 0 && curtains == 0 && !footing.isAir(),
               "remainingFenceBlocks=" + fences + ", remainingCurtains=" + curtains + ", rubble=" + footing
            );
         }
      );
      shot(s, "props_07_cistern_roots", 0.3F);
      Vec3 waterline = new Vec3(-19.5, 86.1, -329.5);
      this.view(s, "cistern_detail", waterline, new Vec3(-28.5, 90.7, -335.5), -29, 86, -336, -29, 95, -336);
      expect(
         s,
         "cistern_roots_from_floor",
         10.0F,
         mc -> mc.player.position().distanceToSqr(waterline) < 1.0 && DungeonPropRenderer.lastDrawn().contains("vault_cistern_roots#0")
      );
      shot(s, "props_08_cistern_roots_detail", 1.0F);
      this.view(s, "cistern_waterline", new Vec3(-23.4, 87.1, -333.1), new Vec3(-28.4, 86.85, -336.0));
      shot(s, "props_09_cistern_waterline", 0.6F);
      this.view(s, "cistern_skylight", new Vec3(-23.7, 92.2, -333.2), new Vec3(-29.6, 98.35, -337.0));
      shot(s, "props_10_cistern_skylight", 0.6F);
      s.action("restore", ANY, 0.1F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            RelicService.set(p, RelicState.EMPTY);
            return null;
         });
         int remaining = this.undoStagedLights(mc);
         if (this.savedCamera != null) {
            mc.options.setCameraType(this.savedCamera);
            this.savedCamera = null;
         }

         HageQa.result(s, "staged_lights_undone", remaining == 0, "remainingLightBlocks=" + remaining);
      });
   }
}
