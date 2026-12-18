package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageStampUpgrade;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class KitchenArtScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String[] ROW = new String[]{
      "hage_kitchen_pantry", "hage_kitchen_mortar_counter", "hage_kitchen_board_counter", null, "hage_kitchen_serving_counter"
   };
   private static final List<KitchenArtScenario.Shot> SHOTS = List.of(
      new KitchenArtScenario.Shot("boil_1_water", "boiled_tatoes", 1, 0, 6, 6, 0),
      new KitchenArtScenario.Shot("boil_2_tato_in_hand", "boiled_tatoes", 3, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("boil_3_boiling", "boiled_tatoes", 4, 0, 0, 40, 20),
      new KitchenArtScenario.Shot("boil_4_simmer", "boiled_tatoes", 5, 0, 18, 18, 0),
      new KitchenArtScenario.Shot("boil_5_ladle", "boiled_tatoes", 7, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("boil_6_ladle_pour", "boiled_tatoes", 8, 0, 0, -2, 0),
      new KitchenArtScenario.Shot("boil_7_served", "boiled_tatoes", 8, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("stew_1_chop_tato", "stewed_tatoes", 4, 2, 0, 0, 0),
      new KitchenArtScenario.Shot("stew_2_chop_carrot", "stewed_tatoes", 7, 3, 0, 0, 0),
      new KitchenArtScenario.Shot("stew_3_simmer", "stewed_tatoes", 11, 0, 24, 24, 0),
      new KitchenArtScenario.Shot("stew_4_served", "stewed_tatoes", 14, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("tempura_1_wheat", "tato_tempura", 2, 0, 8, 8, 0),
      new KitchenArtScenario.Shot("tempura_2_flour", "tato_tempura", 2, 0, 28, 28, 0),
      new KitchenArtScenario.Shot("tempura_3_batter_pour", "tato_tempura", 4, 0, 3, 3, 0),
      new KitchenArtScenario.Shot("tempura_4_slices", "tato_tempura", 7, 3, 0, 0, 0),
      new KitchenArtScenario.Shot("tempura_5_coat", "tato_tempura", 10, 0, 24, 24, 0),
      new KitchenArtScenario.Shot("tempura_6_coated_in_hand", "tato_tempura", 12, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("tempura_7_frying", "tato_tempura", 13, 0, 0, 26, 14),
      new KitchenArtScenario.Shot("tempura_8_flip", "tato_tempura", 15, 0, 0, 0, 30),
      new KitchenArtScenario.Shot("tempura_9_fried", "tato_tempura", 15, 0, 0, 22, 8),
      new KitchenArtScenario.Shot("tempura_9_fried_late", "tato_tempura", 15, 0, 0, 22, 8, true),
      new KitchenArtScenario.Shot("tempura_10_served", "tato_tempura", 18, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("bread_1_dough", "hearth_flatbread", 5, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("bread_2_pat", "hearth_flatbread", 7, 1, 0, 0, 0),
      new KitchenArtScenario.Shot("bread_3_toasting", "hearth_flatbread", 10, 0, 0, 25, 15),
      new KitchenArtScenario.Shot("bread_4_toasted", "hearth_flatbread", 12, 0, 0, 22, 8),
      new KitchenArtScenario.Shot("bread_4_toasted_late", "hearth_flatbread", 12, 0, 0, 22, 8, true),
      new KitchenArtScenario.Shot("bread_5_served", "hearth_flatbread", 15, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("juice_1_sprigs", "moguro_juice", 5, 0, 0, 20, 0),
      new KitchenArtScenario.Shot("juice_2_grind", "moguro_juice", 6, 0, 26, 26, 0),
      new KitchenArtScenario.Shot("juice_3_water_pour", "moguro_juice", 8, 0, 3, 3, 0),
      new KitchenArtScenario.Shot("juice_4_stir", "moguro_juice", 9, 0, 14, 14, 0),
      new KitchenArtScenario.Shot("juice_5_pour_start", "moguro_juice", 11, 0, 1, 1, 0),
      new KitchenArtScenario.Shot("juice_6_pour", "moguro_juice", 11, 0, 9, 9, 0),
      new KitchenArtScenario.Shot("juice_7_flask", "moguro_juice", 12, 0, 0, 20, 0)
   );
   private static final List<String> NIGHT = List.of("boil_1_water", "boil_3_boiling", "stew_3_simmer", "tempura_7_frying", "bread_4_toasted", "juice_6_pour");
   private static final List<String> LEFT = List.of("boil_3_boiling", "stew_1_chop_tato", "tempura_3_batter_pour", "juice_6_pour");
   private CameraType camera;
   private ArmorStand side;
   private int savedW;
   private int savedH;

   @Override
   public String description() {
      return "Churchyard kitchen art: saved-chunk upgrade, idle kitchen and every recipe's key moments in three views, day and night";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 stand = KitchenParts.STAND;
      script.action("stage", GAME, 0.3F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.savedW = mc.getWindow().getScreenWidth();
         this.savedH = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
         HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 30.0F, GameType.ADVENTURE);
      });
      script.command("noon", GAME, 0.4F, "execute in blockclover:hage run time set noon");
      script.waitFor("church", GAME, 0.5F, 85.0F, HageQa.settled(stand.x, stand.z, 2));
      script.action("site", GAME, 0.3F, KitchenArtScenario::site);
      script.action("detached_chunk", GAME, 0.3F, KitchenArtScenario::detached);
      this.views(script, "day_idle", null);

      for (KitchenArtScenario.Shot shot : SHOTS) {
         this.views(script, "day_" + shot.name, shot);
      }

      this.cancelRing(script);
      script.command("midnight", GAME, 0.4F, "execute in blockclover:hage run time set midnight");
      this.views(script, "night_idle", null);

      for (KitchenArtScenario.Shot shot : SHOTS) {
         if (NIGHT.contains(shot.name)) {
            this.views(script, "night_" + shot.name, shot);
         }
      }

      script.action("restore", GAME, 0.4F, (mc, s) -> {
         show(mc, null);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedW, this.savedH);
      });
      script.command("noon_again", GAME, 0.3F, "execute in blockclover:hage run time set noon");
      script.command("back_home", GAME, 0.5F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      script.waitFor("home", GAME, 2.0F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      script.done(GAME, 0.5F);
   }

   private void views(ClientAudit.Script script, String name, KitchenArtScenario.Shot shot) {
      for (String view : List.of("first", "third", "left", "side", "row")) {
         if ((!view.equals("left") || shot == null || LEFT.contains(shot.name)) && (!view.equals("row") || shot == null)) {
            int[] streak = new int[]{0};
            boolean fixed = view.equals("side") || view.equals("row");
            script.action(
               name + "_" + view + "_set", GAME, name.endsWith("idle") && view.equals("first") ? 1.6F : (view.equals("row") ? 0.8F : 0.1F), (mc, s) -> {
                  if (fixed) {
                     if (this.side == null) {
                        this.side = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
                     }

                     if (view.equals("row")) {
                        HageQa.teleport(mc, 79.5, 73.0, 52.5, 180.0F, 0.0F, GameType.ADVENTURE);
                        this.side.snapTo(73.5, 75.3 - this.side.getEyeHeight(), 50.5, 180.0F, 31.0F);
                     } else {
                        this.side.snapTo(76.75, 74.95 - this.side.getEyeHeight(), 48.95, 112.0F, 24.0F);
                     }

                     this.side.setYHeadRot(this.side.getYRot());
                     mc.setCameraEntity(this.side);
                  } else {
                     mc.setCameraEntity(mc.player);
                  }

                  if (view.equals("left")) {
                     CloverClientConfig.swapShoulder();
                  }

                  mc.options.setCameraType(!view.equals("third") && !view.equals("left") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                  show(mc, null);
               }
            );
            Vec3 aim = shot == null ? new Vec3(74.5, 74.1, 47.6) : KitchenBot.part(KitchenPlan.plans().get(shot.recipe).steps().get(shot.index).part());
            if (fixed) {
               script.action(name + "_" + view + "_aim", GAME, 0.0F, (mc, s) -> face(mc, aim));
            } else {
               script.waitFor(name + "_" + view + "_aim", GAME, 0.25F, 6.0F, mc -> {
                  if (!mc.options.getCameraType().isFirstPerson()) {
                     return ShoulderAimScenario.aimAt(mc, aim, streak);
                  } else {
                     face(mc, aim);
                     return true;
                  }
               });
            }

            script.action(name + "_" + view + "_show", GAME, 0.0F, (mc, s) -> show(mc, shot));
            script.capture(name + "_" + view, GAME, 0.3F);
            if (view.equals("left")) {
               script.action(name + "_right_again", GAME, 0.0F, (mc, s) -> CloverClientConfig.swapShoulder());
            }

            if (view.equals("row")) {
               script.action(
                  name + "_row_back",
                  GAME,
                  0.8F,
                  (mc, s) -> HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 30.0F, GameType.ADVENTURE)
               );
            }
         }
      }
   }

   private void cancelRing(ClientAudit.Script script) {
      KitchenArtScenario.Shot shot = SHOTS.get(1);
      int[] streak = new int[]{0};
      Vec3 aim = KitchenBot.part("vessel");
      script.action("cancel_set", GAME, 0.1F, (mc, s) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         show(mc, shot);
      });
      script.waitFor("cancel_aim", GAME, 0.25F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, aim, streak));
      script.action("cancel_hold", GAME, 0.0F, (mc, s) -> mc.options.keyShift.setDown(true));
      script.capture("day_cancel_ring_third", GAME, 0.5F);
      script.action("cancel_release", GAME, 0.0F, (mc, s) -> mc.options.keyShift.setDown(false));
   }

   private static void face(Minecraft mc, Vec3 at) {
      Vec3 d = at.subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
      mc.player.setYHeadRot(mc.player.getYRot());
   }

   private static void show(Minecraft mc, KitchenArtScenario.Shot shot) throws Exception {
      int id = mc.player.getId();
      long now = mc.level.getGameTime();
      KitchenPlan plan = shot == null ? null : KitchenPlan.plans().get(shot.recipe);
      KitchenPlan.Kind kind = shot == null ? null : plan.steps().get(shot.index).kind();
      boolean working = kind == KitchenPlan.Kind.HOLD && shot.held > 0 || kind == KitchenPlan.Kind.HIT && shot.beats > 0;
      HageQa.onServer(
         mc,
         p -> {
            PacketDistributor.sendToPlayer(
               p, new FarmMotionPayload(id, "stove", shot == null ? "" : shot.recipe, working ? "cook" : "", 0, 0, now, 200), new CustomPacketPayload[0]
            );
            return null;
         }
      );
      if (shot == null) {
         KitchenCooks.leave(id);
         lit(mc, false);
      } else {
         KitchenCooks.receive(
            new KitchenCookPayload(
               id, shot.recipe, shot.index, shot.beats, shot.held, now - shot.age, shot.held > 0 ? now - shot.held : -1L, now + shot.left, shot.late
            )
         );
         lit(mc, plan.heated(shot.index));
      }
   }

   private static void lit(Minecraft mc, boolean lit) throws Exception {
      HageQa.onServer(mc, p -> {
         BlockState stove = HageQa.hage(p).getBlockState(FarmSites.STOVE);
         if (stove.hasProperty(BlockStateProperties.LIT) && (Boolean)stove.getValue(BlockStateProperties.LIT) != lit) {
            HageQa.hage(p).setBlock(FarmSites.STOVE, (BlockState)stove.setValue(BlockStateProperties.LIT, lit), 3);
         }

         return null;
      });
   }

   private static boolean is(BlockState state, String id) {
      return id != null
         && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(BlockClover.id(id))
         && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH;
   }

   private static void site(Minecraft mc, ClientAudit.Script s) throws Exception {
      HageQa.onServer(
         mc,
         p -> {
            ServerLevel level = HageQa.hage(p);
            StringBuilder row = new StringBuilder();
            boolean ok = true;

            for (int i = 0; i < 5; i++) {
               BlockState state = level.getBlockState(new BlockPos(71 + i, 73, 47));
               row.append(' ').append(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
               ok &= i == 3 ? is(state, "hage_yard_stove") : is(state, ROW[i]);
            }

            HageQa.result(s, "kitchen_row_in_the_world", ok, row.toString());
            BlockPos lily = new BlockPos(76, 73, 47);
            HageQa.result(
               s,
               "lily_keeps_her_place",
               level.getBlockState(lily).getCollisionShape(level, lily).isEmpty()
                  && level.getBlockState(lily.east()).getCollisionShape(level, lily.east()).isEmpty(),
               "76 and 77 73 47 can be stood in"
            );
            HageQa.result(
               s,
               "church_chunk_marked",
               Boolean.TRUE.equals(level.getChunk(4, 2).getExistingDataOrNull(CloverAttachments.HAGE_KITCHEN_V1)),
               "marker on chunk 4 2"
            );
            return null;
         }
      );
   }

   private static void detached(Minecraft mc, ClientAudit.Script s) throws Exception {
      HageQa.onServer(
         mc,
         p -> {
            ServerLevel level = HageQa.hage(p);
            BlockPos pantry = new BlockPos(71, 73, 47);
            BlockPos mortar = pantry.east();
            BlockPos board = mortar.east();
            BlockPos stove = board.east();
            BlockPos serving = stove.east();
            BlockState grass = ((Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("hage_meadow_grass_low")).orElseThrow()).defaultBlockState();
            LevelChunk old = new LevelChunk(level, new ChunkPos(4, 2));
            write(old, pantry, grass);
            write(old, mortar, grass);
            write(old, serving, Blocks.SHORT_GRASS.defaultBlockState());
            int changed = HageStampUpgrade.KITCHEN.apply(old);
            HageQa.result(
               s,
               "saved_chunk_gets_the_kitchen",
               changed == 4
                  && is(old.getBlockState(pantry), ROW[0])
                  && is(old.getBlockState(mortar), ROW[1])
                  && is(old.getBlockState(board), ROW[2])
                  && is(old.getBlockState(serving), ROW[4])
                  && old.getBlockState(stove).isAir()
                  && old.getBlockState(serving.east()).isAir()
                  && old.getBlockEntities().isEmpty(),
               changed + " cells: " + old.getBlockState(pantry) + " " + old.getBlockState(serving)
            );
            write(old, board, Blocks.AIR.defaultBlockState());
            HageQa.result(
               s,
               "second_visit_changes_nothing",
               HageStampUpgrade.KITCHEN.apply(old) == 0 && old.getBlockState(board).isAir(),
               "a counter removed after the upgrade stays removed"
            );
            LevelChunk edited = new LevelChunk(level, new ChunkPos(4, 2));
            BlockState chest = Blocks.CHEST.defaultBlockState();
            BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
            write(edited, mortar, chest);
            write(edited, serving, planks);
            changed = HageStampUpgrade.KITCHEN.apply(edited);
            HageQa.result(
               s,
               "edited_cells_are_left_alone",
               changed == 2
                  && edited.getBlockState(mortar) == chest
                  && edited.getBlockState(serving) == planks
                  && is(edited.getBlockState(pantry), ROW[0])
                  && is(edited.getBlockState(board), ROW[2]),
               changed + " cells; player blocks kept: " + edited.getBlockState(mortar) + " " + edited.getBlockState(serving)
            );
            LevelChunk other = new LevelChunk(level, new ChunkPos(5, 2));
            HageQa.result(
               s,
               "other_chunks_untouched",
               HageStampUpgrade.KITCHEN.apply(other) == 0 && !Boolean.TRUE.equals(other.getExistingDataOrNull(CloverAttachments.HAGE_KITCHEN_V1)),
               "chunk 5 2"
            );
            return null;
         }
      );
   }

   private static void write(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }

   private record Shot(String name, String recipe, int index, int beats, int held, int age, int left, boolean late) {
      Shot(String name, String recipe, int index, int beats, int held, int age, int left) {
         this(name, recipe, index, beats, held, age, left, false);
      }
   }
}
