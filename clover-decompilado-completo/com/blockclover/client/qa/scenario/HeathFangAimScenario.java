package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.ClientPageCast;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.stats.CloverMana;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class HeathFangAimScenario implements ClientQaScenario {
   private final ClientQaScenario delegate = selectDelegate();
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE_X = 3200;
   private static final int SITE_Z = 3200;
   private static final int SPACING = 40;
   private static final double TOLERANCE = 0.35;
   private static final double FLOOR_TOLERANCE = 0.1;
   private final List<String> rows = new ArrayList<>();
   private final Map<Long, Vec3> serverAims = new ConcurrentHashMap<>();
   private HeathFangAimScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private Vec3 origin;
   private Mob husk;
   private volatile Vec3 pressPoint;
   private long lastRequest = Long.MIN_VALUE;
   private long last = -1L;
   private int passed;
   private int failed;
   private final Consumer<Post> press = event -> {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && ClientPageCast.requestedAt() != this.lastRequest) {
         this.lastRequest = ClientPageCast.requestedAt();
         this.pressPoint = CloverShoulderAim.castTarget(mc.player, 1.0F, 16.0);
      }
   };
   private final Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post> serverTick = event -> {
      List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
      if (!players.isEmpty()) {
         ServerPlayer p = players.getFirst();
         Vec3 aim = CloverAimServer.castTarget(p, 16.0);
         if (aim != null) {
            this.serverAims.put(p.level().getGameTime(), aim);
         }

         this.serverAims.keySet().removeIf(t -> t < p.level().getGameTime() - 200L);
      }
   };

   private static ClientQaScenario selectDelegate() {
      String mode = System.getenv("CLOVER_QA_HEATH_MODE");
      if ("live_aim".equals(mode)) {
         return new HeathFangLiveAimScenario();
      } else {
         return "pvp".equals(mode) ? new HeathFangPvpClientScenario() : null;
      }
   }

   @Override
   public boolean needsWorld() {
      return this.delegate == null || this.delegate.needsWorld();
   }

   @Override
   public long timeoutSeconds() {
      return this.delegate != null ? this.delegate.timeoutSeconds() : ClientQaScenario.super.timeoutSeconds();
   }

   @Override
   public String description() {
      return this.delegate != null
         ? this.delegate.description()
         : "Heavenly Ice Fang lands on the crosshair's ground point: open ground, range, sky, walls, plants, fence, enemy, steps, moving, turning";
   }

   private static BlockState leaves() {
      return (BlockState)Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
   }

   private static List<HeathFangAimScenario.Block> row(int dz, int half, int height, BlockState state) {
      List<HeathFangAimScenario.Block> out = new ArrayList<>();

      for (int x = -half; x <= half; x++) {
         for (int y = 0; y < height; y++) {
            out.add(new HeathFangAimScenario.Block(x, y, dz, state));
         }
      }

      return out;
   }

   private static List<HeathFangAimScenario.Case> cases() {
      BlockState stone = Blocks.STONE.defaultBlockState();
      List<HeathFangAimScenario.Block> none = List.of();
      return List.of(
         new HeathFangAimScenario.Case("ground_3", none, new Vec3(0.0, 0.0, -3.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("ground_8", none, new Vec3(0.0, 0.0, -8.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("ground_15", none, new Vec3(0.0, 0.0, -15.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("past_range_24", none, new Vec3(0.0, 0.0, -24.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("sky", none, new Vec3(3.0, 14.0, -10.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("wall_face_north", row(-8, 3, 4, stone), new Vec3(0.0, 2.0, -7.5), 0.0, "still", false),
         new HeathFangAimScenario.Case("wall_face_south", row(8, 3, 4, stone), new Vec3(0.0, 2.0, 7.5), 0.0, "still", false),
         new HeathFangAimScenario.Case(
            "wall_face_east",
            List.of(
               new HeathFangAimScenario.Block(8, 0, -1, stone),
               new HeathFangAimScenario.Block(8, 1, -1, stone),
               new HeathFangAimScenario.Block(8, 2, -1, stone),
               new HeathFangAimScenario.Block(8, 0, 0, stone),
               new HeathFangAimScenario.Block(8, 1, 0, stone),
               new HeathFangAimScenario.Block(8, 2, 0, stone),
               new HeathFangAimScenario.Block(8, 0, 1, stone),
               new HeathFangAimScenario.Block(8, 1, 1, stone),
               new HeathFangAimScenario.Block(8, 2, 1, stone)
            ),
            new Vec3(7.5, 1.5, 0.2),
            0.0,
            "still",
            false
         ),
         new HeathFangAimScenario.Case("wall_base_south", row(8, 3, 4, stone), new Vec3(0.0, 0.15, 7.5), 0.0, "still", false),
         new HeathFangAimScenario.Case("tall_grass", row(-5, 2, 1, Blocks.TALL_GRASS.defaultBlockState()), new Vec3(0.0, 0.0, -6.5), 0.0, "still", false),
         new HeathFangAimScenario.Case(
            "flowers",
            concat(row(-5, 2, 1, Blocks.POPPY.defaultBlockState()), row(-6, 2, 1, Blocks.DANDELION.defaultBlockState())),
            new Vec3(0.0, 0.0, -5.5),
            0.0,
            "still",
            false
         ),
         new HeathFangAimScenario.Case("leaves", row(-5, 2, 3, leaves()), new Vec3(0.0, 0.0, -7.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("fence", row(-6, 2, 1, Blocks.OAK_FENCE.defaultBlockState()), new Vec3(0.0, 0.0, -8.0), 0.0, "still", false),
         new HeathFangAimScenario.Case("enemy_body", none, new Vec3(0.0, 1.0, -8.0), 0.0, "still", true),
         new HeathFangAimScenario.Case("step_top", row(-6, 2, 1, stone), new Vec3(0.0, 1.0, -6.0), 1.0, "still", false),
         new HeathFangAimScenario.Case("step_riser", row(-6, 2, 1, stone), new Vec3(0.0, 0.5, -5.5), 0.0, "still", false),
         new HeathFangAimScenario.Case(
            "slope_tread",
            row(-6, 2, 1, (BlockState)Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)),
            new Vec3(0.0, 0.5, -5.75),
            0.5,
            "still",
            false
         ),
         new HeathFangAimScenario.Case("sprinting", none, new Vec3(0.0, 0.0, -14.0), 0.0, "sprint", false),
         new HeathFangAimScenario.Case("fast_turn", none, new Vec3(0.0, 0.0, -9.0), 0.0, "turn", false)
      );
   }

   private static List<HeathFangAimScenario.Block> concat(List<HeathFangAimScenario.Block> a, List<HeathFangAimScenario.Block> b) {
      List<HeathFangAimScenario.Block> out = new ArrayList<>(a);
      out.addAll(b);
      return out;
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (this.delegate != null) {
         this.delegate.build(s);
      } else {
         HageQa.allPages(s);
         s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.player != null && mc.level != null && mc.gui.screen() == null;
         });
         s.action(
            "save",
            GAME,
            0.0F,
            (mc, audit) -> {
               this.camera = mc.options.getCameraType();
               this.battle = BattleMode.on();
               this.saved = HageQa.onServer(
                  mc,
                  p -> new HeathFangAimScenario.Saved(
                     p.level().dimension(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getInventory().getSelectedSlot(),
                     p.getInventory().getItem(0).copy(),
                     CloverMana.current(p)
                  )
               );
            }
         );
         s.command("day", GAME, 0.0F, "time set noon");
         s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 3200.5 -60 3200.5");
         s.command("old_husks", GAME, 0.2F, "kill @e[tag=clover_qa_fang_aim]");
         s.action("equip", GAME, 0.3F, (mc, audit) -> {
            HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
               return null;
            });
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            NeoForge.EVENT_BUS.addListener(Post.class, this.press);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, this.serverTick);
         });
         HageQa.drawBook(s, "heath", "heath");
         List<HeathFangAimScenario.Case> all = cases();

         for (int i = 0; i < all.size(); i++) {
            this.run(s, all.get(i), i);
         }

         s.action(
            "restore",
            GAME,
            0.0F,
            (mc, audit) -> {
               NeoForge.EVENT_BUS.unregister(this.press);
               NeoForge.EVENT_BUS.unregister(this.serverTick);
               mc.options.keyUp.setDown(false);
               mc.options.keySprint.setDown(false);
               Files.writeString(audit.output().resolve("heath-fang-aim.csv"), String.join("\n", this.rows) + "\n");
               HageQa.onServer(
                  mc,
                  p -> {
                     for (int ix = 0; ix < all.size(); ix++) {
                        place(p.level(), base(p.level(), ix), all.get(ix), true);
                     }

                     p.getInventory().setItem(0, this.saved.bookSlot());
                     p.getInventory().setSelectedSlot(this.saved.slot());
                     p.setGameMode(this.saved.mode());
                     CloverMana.set(p, this.saved.mana());
                     return p.teleportTo(
                        p.level().getServer().getLevel(this.saved.level()),
                        this.saved.at().x,
                        this.saved.at().y,
                        this.saved.at().z,
                        Set.of(),
                        this.saved.yaw(),
                        this.saved.pitch(),
                        true
                     );
                  }
               );
               if (this.battle != BattleMode.on()) {
                  KeyMapping.click(BattleMode.KEY.getKey());
               }

               mc.options.setCameraType(this.camera);
               audit.log(String.format(Locale.ROOT, "fang aim summary: %d passed, %d failed", this.passed, this.failed));
            }
         );
         s.done(GAME, 0.1F);
      }
   }

   private static BlockPos base(ServerLevel level, int index) {
      int x = 3200 + 40 * index;
      int z = 3200;
      int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z) + 1;
      return new BlockPos(x, y, z);
   }

   private static void place(ServerLevel level, BlockPos at, HeathFangAimScenario.Case c, boolean clear) {
      for (HeathFangAimScenario.Block b : c.fixture()) {
         BlockPos pos = at.offset(b.dx(), b.dy(), b.dz());
         level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
         if (b.state().is(Blocks.TALL_GRASS)) {
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
         }
      }

      if (!clear) {
         for (HeathFangAimScenario.Block bx : c.fixture()) {
            BlockPos pos = at.offset(bx.dx(), bx.dy(), bx.dz());
            if (bx.state().is(Blocks.TALL_GRASS)) {
               DoublePlantBlock.placeAt(level, bx.state(), pos, 2);
            } else {
               level.setBlock(pos, bx.state(), 2);
            }
         }
      }
   }

   private void run(ClientAudit.Script s, HeathFangAimScenario.Case c, int index) {
      s.waitFor(
         c.name() + "_page_ready",
         GAME,
         0.0F,
         30.0F,
         mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) == 0.0F
            && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
      );
      s.action(c.name() + "_site", GAME, 0.0F, (mc, audit) -> this.origin = HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();
         BlockPos at = base(level, index);
         place(level, at, c, false);
         Vec3 feet = new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
         float yaw = c.motion().equals("turn") ? 60.0F : (float)Math.toDegrees(Math.atan2(-c.target().x, c.target().z));
         p.teleportTo(level, feet.x, feet.y, feet.z, Set.of(), yaw, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         CloverMana.fill(p);
         if (this.husk != null) {
            this.husk.discard();
         }

         this.husk = null;
         if (c.enemy()) {
            this.husk = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            this.husk.setNoAi(true);
            this.husk.setPersistenceRequired();
            this.husk.addTag("clover_qa_fang_aim");
            this.husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
            this.husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            this.husk.setHealth(500.0F);
            this.husk.snapTo(feet.x + c.target().x, feet.y, feet.z + c.target().z, 0.0F, 0.0F);
            level.addFreshEntity(this.husk);
         }

         return feet;
      }));
      int[] steady = new int[]{0};
      int[] ticks = new int[]{0};
      String cast = c.motion();
      switch (cast) {
         case "sprint":
            s.waitFor(c.name() + "_settle", GAME, 0.3F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(c.target()), steady));
            s.waitFor(c.name() + "_run_and_press", GAME, 0.0F, 8.0F, mc -> {
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               ShoulderAimScenario.aimAt(mc, this.origin.add(c.target()), steady);
               if (++ticks[0] == 10) {
                  HageQa.castPage(mc, "heath_heavenly_ice_fang");
               }

               return ticks[0] >= 10;
            });
            break;
         case "turn":
            s.waitFor(
               c.name() + "_off_target",
               GAME,
               0.3F,
               8.0F,
               mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(c.target().yRot((float)Math.toRadians(70.0))), steady)
            );
            s.waitFor(c.name() + "_swing_and_press", GAME, 0.0F, 8.0F, mc -> {
               float[] look = new float[]{mc.player.getYRot(), mc.player.getXRot()};
               int[] none = new int[]{0};
               ShoulderAimScenario.aimAt(mc, this.origin.add(c.target()), none);
               float wanted = mc.player.getYRot();
               float step = Math.clamp(Mth.wrapDegrees(wanted - look[0]), -35.0F, 35.0F);
               mc.player.setYRot(look[0] + step);
               mc.player.yRotO = look[0] + step;
               mc.player.setYHeadRot(look[0] + step);
               boolean arrived = Math.abs(Mth.wrapDegrees(wanted - look[0])) <= 35.0F;
               if (arrived) {
                  HageQa.castPage(mc, "heath_heavenly_ice_fang");
               }

               return arrived;
            });
            break;
         default:
            s.waitFor(c.name() + "_aim", GAME, 0.3F, 12.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(c.target()), steady));
            s.action(c.name() + "_battle_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "heath_heavenly_ice_fang"));
      }

      CloverHeathEventPayload[] cast = new CloverHeathEventPayload[1];
      s.waitForTicks(c.name() + "_cast", GAME, 0.0F, 20, 5.0F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "heath_heavenly_ice_fang".equals(active.moveId()) && active.startTick() > this.last) {
            for (CloverHeathEventPayload e : ClientHeathEffects.events(mc.player.getId(), active.startTick())) {
               if ("cast".equals(e.event())) {
                  cast[0] = e;
                  this.last = e.start();
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      });
      s.action(
         c.name() + "_compare",
         GAME,
         0.0F,
         (mc, audit) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            CloverHeathEventPayload e = cast[0];
            Vec3 crosshair = this.pressPoint;
            Vec3 server = this.serverAims.get(e.start() + 1L);
            float yaw = e.yaw();
            double floor = this.origin.y + c.floor();
            Vec3 aim = e.pos();
            double ground = CloverCastService.ground(mc.level, aim.add(0.0, 0.01, 0.0));
            Vec3 foot = foot(e.origin(), ground, yaw, aim);
            boolean ok;
            String detail;
            if (crosshair == null) {
               ok = false;
               detail = "no shoulder crosshair point on the press";
            } else {
               Vec3 want = foot(e.origin(), floor, yaw, new Vec3(crosshair.x, floor, crosshair.z));
               double error = Math.hypot(foot.x - want.x, foot.z - want.z);
               double drop = Math.abs(ground - floor);
               double aimError = Math.hypot(aim.x - crosshair.x, aim.z - crosshair.z);
               ok = error <= 0.35 && drop <= 0.1;
               detail = String.format(
                  Locale.ROOT,
                  "crosshair (%.2f, %.2f, %.2f) server-aim %s aim (%.2f, %.2f, %.2f) ground %.2f foot (%.2f, %.2f) want (%.2f, %.2f) foot-error %.2f floor-error %.2f aim-xz-error %.2f",
                  crosshair.x - this.origin.x,
                  crosshair.y - this.origin.y,
                  crosshair.z - this.origin.z,
                  server == null
                     ? "none"
                     : String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", server.x - this.origin.x, server.y - this.origin.y, server.z - this.origin.z),
                  aim.x - this.origin.x,
                  aim.y - this.origin.y,
                  aim.z - this.origin.z,
                  ground - this.origin.y,
                  foot.x - this.origin.x,
                  foot.z - this.origin.z,
                  want.x - this.origin.x,
                  want.z - this.origin.z,
                  error,
                  drop,
                  aimError
               );
               this.rows
                  .add(
                     String.format(
                        Locale.ROOT,
                        "%s,%b,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f",
                        c.name(),
                        ok,
                        crosshair.x - this.origin.x,
                        crosshair.y - this.origin.y,
                        crosshair.z - this.origin.z,
                        aim.x - this.origin.x,
                        aim.y - this.origin.y,
                        aim.z - this.origin.z,
                        ground - this.origin.y,
                        foot.x - this.origin.x,
                        foot.z - this.origin.z,
                        want.x - this.origin.x,
                        want.z - this.origin.z,
                        error
                     )
                  );
            }

            if (ok) {
               this.passed++;
            } else {
               this.failed++;
            }

            HageQa.result(audit, c.name(), ok, detail);
            HageQa.onServer(mc, p -> {
               if (this.husk != null) {
                  this.husk.discard();
               }

               this.husk = null;
               return null;
            });
         }
      );
      if (index == 0) {
         this.rows.add(0, "case,pass,crosshair_x,crosshair_y,crosshair_z,aim_x,aim_y,aim_z,ground_y,foot_x,foot_z,want_x,want_z,foot_error");
      }
   }

   private static Vec3 foot(Vec3 origin, double ground, float yaw, Vec3 aim) {
      Vec3 groundOrigin = new Vec3(origin.x, ground, origin.z);
      return CloverHeathGeometry.world(groundOrigin, yaw, CloverHeathGeometry.fangFoot(CloverHeathGeometry.local(groundOrigin, yaw, aim)));
   }

   private record Block(int dx, int dy, int dz, BlockState state) {
   }

   private record Case(String name, List<HeathFangAimScenario.Block> fixture, Vec3 target, double floor, String motion, boolean enemy) {
   }

   private record Saved(ResourceKey<Level> level, Vec3 at, float yaw, float pitch, GameType mode, int slot, ItemStack bookSlot, double mana) {
   }
}
