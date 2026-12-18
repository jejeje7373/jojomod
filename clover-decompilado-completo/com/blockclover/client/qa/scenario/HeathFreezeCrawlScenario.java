package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.vfx.CloverHeathFoldQa;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HeathFreezeCrawlScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2776;
   private static final int TARGET = 8;
   private static final Object[][] CASES = new Object[][]{
      {"up1", new int[][]{{5, 1}}},
      {"up2", new int[][]{{4, 1}, {6, 2}}},
      {"up3", new int[][]{{3, 1}, {5, 2}, {7, 3}}},
      {"down1", new int[][]{{5, -1}}},
      {"up6", new int[][]{{2, 1}, {3, 2}, {4, 3}, {5, 4}, {6, 5}, {7, 6}}}
   };
   private HeathFreezeCrawlScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private Vec3 origin;
   private int husk;
   private Difficulty difficulty;
   private long cast;
   private final StringBuilder cellsCsv = new StringBuilder("case,x,y,z,solid_ahead,solid_behind" + System.lineSeparator());
   private final StringBuilder piecesCsv = new StringBuilder("case,layer,x,y,z,height,gap,ox,oy,oz" + System.lineSeparator());
   private final StringBuilder csv = new StringBuilder("case,cells,tops,faces,bad_tops,bad_faces,risers_covered,risers,worst_top,freeze_on_target\n");

   @Override
   public String description() {
      return "Ground Freeze crawls up and down real block steps to a raised or lowered target";
   }

   @Override
   public void build(ClientAudit.Script s) {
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
         (mc, a) -> {
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            this.saved = HageQa.onServer(
               mc,
               p -> new HeathFreezeCrawlScenario.Saved(
                  p.level().dimension(),
                  p.position(),
                  p.getYRot(),
                  p.getXRot(),
                  p.gameMode(),
                  p.getInventory().getSelectedSlot(),
                  p.getInventory().getItem(0).copy(),
                  p.getHealth(),
                  CloverMana.current(p)
               )
            );
         }
      );
      s.command("day", GAME, 0.0F, "time set noon");
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2776.5 -60 2776.5");
      s.action("equip", GAME, 0.3F, (mc, a) -> {
         this.origin = HageQa.onServer(mc, p -> {
            int y = p.level().getChunk(173, 173).getHeight(Types.MOTION_BLOCKING, 2776, 2776) + 1;
            Vec3 at = new Vec3(2776.5, y, 2776.5);
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
            this.difficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            return at;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         CloverHeathFoldQa.record = true;
      });
      HageQa.drawBook(s, "heath", "heath");

      for (Object[] c : CASES) {
         this.run(s, (String)c[0], (int[][])c[1]);
      }

      s.action(
         "restore",
         GAME,
         0.0F,
         (mc, a) -> {
            CloverHeathFoldQa.record = false;
            Files.writeString(a.output().resolve("freeze_crawl.csv"), this.csv.toString());
            Files.writeString(a.output().resolve("freeze_crawl_faces.csv"), this.cellsCsv.toString());
            Files.writeString(a.output().resolve("freeze_crawl_pieces.csv"), this.piecesCsv.toString());
            mc.setCameraEntity(mc.player);
            HageQa.onServer(
               mc,
               p -> {
                  this.ground(p.level(), new int[0][]);
                  Entity mob = p.level().getEntity(this.husk);
                  if (mob != null) {
                     mob.discard();
                  }

                  p.getInventory().setItem(0, this.saved.book());
                  p.getInventory().setSelectedSlot(this.saved.slot());
                  p.setGameMode(this.saved.mode());
                  p.setHealth(this.saved.hp());
                  CloverMana.set(p, this.saved.mana());
                  if (this.difficulty != null) {
                     p.level().getServer().setDifficulty(this.difficulty, true);
                  }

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
         }
      );
      s.done(GAME, 0.1F);
   }

   private void run(ClientAudit.Script s, String name, int[][] steps) {
      double rise = height(steps, 8);
      s.waitFor(name + "_ready", GAME, 0.0F, 45.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_ground_freeze", 0.0F) == 0.0F);
      s.action(name + "_build", GAME, 0.0F, (mc, a) -> this.husk = HageQa.onServer(mc, p -> {
         CloverHeathFoldQa.pieces.clear();
         Entity old = p.level().getEntity(this.husk);
         if (old != null) {
            old.discard();
         }

         this.ground(p.level(), steps);
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         CloverMana.fill(p);
         Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         mob.setNoAi(true);
         mob.setPersistenceRequired();
         mob.addTag("clover_qa_heath");
         mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(150.0);
         mob.setHealth(150.0F);
         mob.snapTo(this.origin.x, this.origin.y + rise, this.origin.z + 8.0, 180.0F, 0.0F);
         p.level().addFreshEntity(mob);
         return mob.getId();
      }));
      int[] steady = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.2F, 10.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(0.0, rise + 0.1, 8.0), steady));
      s.action(name + "_press", GAME, 0.0F, (mc, a) -> {
         this.cast = -1L;
         HageQa.castPage(mc, "heath_ground_freeze");
      });
      s.waitFor(name + "_cast", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "heath_ground_freeze".equals(active.moveId())) {
            this.cast = active.startTick();
            return true;
         } else {
            return false;
         }
      });
      if (name.equals("up3")) {
         s.waitFor(name + "_crawl", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() >= this.cast + 28L);
         s.action(name + "_first", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
         s.capture("freeze_crawl_" + name + "_first_crawl", GAME, 0.05F);
         s.action(name + "_third_again", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      }

      s.waitFor(name + "_impact", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() >= this.cast + 36L);
      s.action(name + "_check", GAME, 0.0F, (mc, a) -> {
         this.check(s, mc, name, steps);
         this.ridges(s, mc, name);
      });
      s.capture("freeze_crawl_" + name + "_third", GAME, 0.0F);
      this.side(s, name, rise, "_side");
      s.waitFor(name + "_freeze_event", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() >= this.cast + 50L);
      s.action(
         name + "_freeze",
         GAME,
         0.0F,
         (mc, a) -> {
            boolean frozen = ClientHeathEffects.events(mc.player.getId(), this.cast)
               .stream()
               .anyMatch(e -> e.event().equals("freeze") && e.targetId() == this.husk);
            boolean want = Math.abs(rise) <= 4.0;
            HageQa.result(
               s,
               name + (want ? "_freeze_lands_on_target" : "_out_of_reach_not_frozen"),
               frozen == want,
               "target " + rise + " blocks off the caster's ground, frozen " + frozen
            );
            this.csv.append(frozen).append('\n');
         }
      );
      if (!(Math.abs(rise) > 4.0)) {
         s.waitFor(name + "_break", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() >= this.cast + 80L);
         s.action(name + "_fog", GAME, 0.0F, (mc, a) -> this.fog(s, mc, name));
         if (name.equals("up2") || name.equals("up3")) {
            s.capture("freeze_crawl_" + name + "_break_third", GAME, 0.0F);
            this.side(s, name, rise, "_break_side");
         }
      }
   }

   private void side(ClientAudit.Script s, String name, double rise, String shot) {
      s.action(name + shot + "_eye", GAME, 0.0F, (mc, a) -> {
         Vec3 at = this.origin.add(9.0, rise / 2.0 + 2.2, 4.0);
         Vec3 aim = this.origin.add(0.0, rise / 2.0, 4.0).subtract(at);
         ArmorStand eye = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         float look = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
         eye.snapTo(at.x, at.y - eye.getEyeHeight(), at.z, look, pitch);
         eye.setYHeadRot(look);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity(eye);
      });
      s.capture("freeze_crawl_" + name + shot, GAME, 0.1F);
      s.action(name + shot + "_back", GAME, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
   }

   private void ridges(ClientAudit.Script s, Minecraft mc, String name) {
      int n = 0;
      int bad = 0;
      double worst = 0.0;

      for (Entry<String, List<double[]>> e : CloverHeathFoldQa.pieces.entrySet()) {
         if (e.getKey().startsWith("ridge_") || e.getKey().equals("rim_crest")) {
            for (double[] p : e.getValue()) {
               if (!(p[3] - p[1] < 0.05)) {
                  n++;
                  double gap = p[1] - surface(mc.level, p[0], p[1] + 0.01, p[2]);
                  double base = p[5] - surface(mc.level, p[4], p[5] + 0.01, p[6]);
                  this.pieceCsv(name, e.getKey(), p, gap);
                  if (!(gap <= 0.3)
                     && !beside(mc.level, p, 0.35)
                     && (!(base >= -0.6) || !(base <= 0.3))
                     && !beside(mc.level, new double[]{p[4], p[5], p[6]}, 0.35)) {
                     bad++;
                     worst = Math.max(worst, Double.isNaN(gap) ? 99.0 : gap);
                  }
               }
            }
         }
      }

      HageQa.result(
         s, name + "_ridges_on_ground", n > 0 && bad == 0, bad + "/" + n + " crystals floating (worst " + String.format(Locale.ROOT, "%.2f", worst) + ")"
      );
   }

   private void fog(ClientAudit.Script s, Minecraft mc, String name) {
      int n = 0;
      int bad = 0;
      double worst = 0.0;

      for (String id : new String[]{"puff", "dryice"}) {
         for (double[] p : CloverHeathFoldQa.pieces.getOrDefault(id, List.of())) {
            if (!(p[3] - p[1] < 0.05)) {
               n++;
               double ground = Double.NEGATIVE_INFINITY;

               for (double k : new double[]{-1.0, 0.0, 1.0}) {
                  double g = topAt(mc.level, p[4], p[5] + 5.0, p[6] + k);
                  if (g > ground) {
                     ground = g;
                  }
               }

               double gap = p[5] - ground;
               this.pieceCsv(name, id, p, gap);
               if (!(gap <= 0.5)) {
                  bad++;
                  worst = Math.max(worst, Double.isFinite(gap) ? gap : 99.0);
               }
            }
         }
      }

      HageQa.result(
         s,
         name + "_break_fog_on_steps",
         n > 0 && bad == 0,
         bad + "/" + n + " fog lumps above the steps (worst " + String.format(Locale.ROOT, "%.2f", worst) + ")"
      );
   }

   private static double topAt(Level level, double x, double y, double z) {
      MutableBlockPos p = new MutableBlockPos();

      for (int by = (int)Math.floor(y); by > (int)Math.floor(y) - 10; by--) {
         VoxelShape shape = level.getBlockState(p.set((int)Math.floor(x), by, (int)Math.floor(z))).getCollisionShape(level, p);
         if (!shape.isEmpty()) {
            return by + shape.max(Axis.Y);
         }
      }

      return Double.NaN;
   }

   private void pieceCsv(String name, String layer, double[] p, double gap) {
      this.piecesCsv
         .append(name)
         .append(',')
         .append(layer)
         .append(',')
         .append(String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.3f,%.3f", p[0] - this.origin.x, p[1] - this.origin.y, p[2] - this.origin.z, p[3] - p[1], gap))
         .append(String.format(Locale.ROOT, ",%.3f,%.3f,%.3f", p[4] - this.origin.x, p[5] - this.origin.y, p[6] - this.origin.z))
         .append(System.lineSeparator());
   }

   private static boolean beside(Level level, double[] p, double r) {
      for (double dx : new double[]{-r, 0.0, r}) {
         for (double dz : new double[]{-r, 0.0, r}) {
            if (solid(level, p[0] + dx, p[1] - 0.05, p[2] + dz)) {
               return true;
            }
         }
      }

      return false;
   }

   private void check(ClientAudit.Script s, Minecraft mc, String name, int[][] steps) {
      List<double[]> cells = CloverHeathFoldQa.cells;
      int tops = 0;
      int faces = 0;
      int badTops = 0;
      int badFaces = 0;
      double worst = 0.0;
      HashSet<Long> rows = new HashSet<>();

      for (double[] c : cells) {
         if (c[3] == 0.0) {
            tops++;
            double floor = surface(mc.level, c[0], c[1], c[2]);
            double gap = c[1] - floor;
            if (!(gap >= -0.01) || !(gap <= 0.12)) {
               badTops++;
               worst = Math.max(worst, Math.abs(gap));
            }
         } else {
            faces++;
            boolean ahead = solid(mc.level, c[0] + c[4] * 0.06, c[1], c[2] + c[5] * 0.06);
            boolean behind = solid(mc.level, c[0] - c[4] * 0.06, c[1], c[2] - c[5] * 0.06);
            if (ahead == behind) {
               badFaces++;
            }

            this.cellsCsv
               .append(name)
               .append(',')
               .append(String.format(Locale.ROOT, "%.3f,%.3f,%.3f", c[0] - this.origin.x, c[1] - this.origin.y, c[2] - this.origin.z))
               .append(',')
               .append(ahead)
               .append(',')
               .append(behind)
               .append(System.lineSeparator());
            rows.add(Math.round((c[0] * c[4] + c[2] * c[5]) * 2.0));
         }
      }

      int risers = 0;
      int last = 0;

      for (int[] st : steps) {
         if (st[1] != last && Math.abs(st[1]) <= 4.0) {
            risers++;
         }

         last = st[1];
      }

      HageQa.result(s, name + "_sheet_drawn", tops > 0, cells.size() + " cells");
      HageQa.result(s, name + "_tops_on_blocks", badTops == 0, badTops + "/" + tops + " off the surface (worst " + worst + ")");
      HageQa.result(s, name + "_faces_on_risers", badFaces == 0, badFaces + "/" + faces + " not on a block face");
      HageQa.result(s, name + "_risers_covered", rows.size() >= risers, rows.size() + " covered of " + risers);
      this.csv
         .append(name)
         .append(',')
         .append(cells.size())
         .append(',')
         .append(tops)
         .append(',')
         .append(faces)
         .append(',')
         .append(badTops)
         .append(',')
         .append(badFaces)
         .append(',')
         .append(rows.size())
         .append(',')
         .append(risers)
         .append(',')
         .append(worst)
         .append(',');
   }

   private static double height(int[][] steps, int row) {
      int h = 0;

      for (int[] st : steps) {
         if (row >= st[0]) {
            h = st[1];
         }
      }

      return h;
   }

   private void ground(ServerLevel level, int[][] steps) {
      int ox = (int)Math.floor(this.origin.x);
      int oz = (int)Math.floor(this.origin.z);
      int y0 = (int)Math.floor(this.origin.y);
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -7; x <= 7; x++) {
         for (int k = 1; k <= 14; k++) {
            level.setBlockAndUpdate(pos.set(ox + x, y0 - 1, oz + k), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int y = 0; y < 8; y++) {
               level.setBlockAndUpdate(pos.set(ox + x, y0 + y, oz + k), Blocks.AIR.defaultBlockState());
            }

            int h = (int)height(steps, k);
            if (h < 0) {
               level.setBlockAndUpdate(pos.set(ox + x, y0 - 1, oz + k), Blocks.AIR.defaultBlockState());
            }

            for (int y = 0; y < h; y++) {
               level.setBlockAndUpdate(pos.set(ox + x, y0 + y, oz + k), Blocks.STONE.defaultBlockState());
            }
         }
      }
   }

   private static boolean solid(Level level, double x, double y, double z) {
      BlockPos p = BlockPos.containing(x, y, z);
      return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
   }

   private static double surface(Level level, double x, double y, double z) {
      MutableBlockPos p = new MutableBlockPos();

      for (int by = (int)Math.floor(y); by > (int)Math.floor(y) - 4; by--) {
         VoxelShape shape = level.getBlockState(p.set((int)Math.floor(x), by, (int)Math.floor(z))).getCollisionShape(level, p);
         if (!shape.isEmpty()) {
            return by + shape.max(Axis.Y);
         }
      }

      return Double.NaN;
   }

   private record Saved(ResourceKey<Level> level, Vec3 at, float yaw, float pitch, GameType mode, int slot, ItemStack book, float hp, double mana) {
   }
}
