package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.vfx.CloverHeathSource;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxMove;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class HeathFangLiveAimScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE_X = 3600;
   private static final int SITE_Z = 3600;
   private static final int SPACING = 44;
   private HeathFangLiveAimScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private final Map<SoundSource, Double> savedVolumes = new EnumMap<>(SoundSource.class);
   private Vec3 origin;
   private Mob husk;
   private float hpBefore;
   private long lastCastStart = -1L;
   private boolean warmBeforeFirstCast;
   private final List<String> rows = new ArrayList<>();

   @Override
   public String description() {
      return "Heavenly Ice Fang live aim: warmup, crosshair glide/lock, stairs/step/2b-ledge/air, post-lock dodge miss, locked audio";
   }

   private static List<HeathFangLiveAimScenario.Block> slab(int x0, int x1, int y0, int y1, int z0, int z1, BlockState state) {
      List<HeathFangLiveAimScenario.Block> out = new ArrayList<>();

      for (int x = x0; x <= x1; x++) {
         for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
               out.add(new HeathFangLiveAimScenario.Block(x, y, z, state));
            }
         }
      }

      return out;
   }

   private static List<HeathFangLiveAimScenario.Case> cases() {
      BlockState stone = Blocks.STONE.defaultBlockState();
      BlockState stair = (BlockState)Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
      return List.of(
         new HeathFangLiveAimScenario.Case(
            "flat_sweep",
            List.of(),
            new Vec3(-3.0, 0.0, -9.0),
            new Vec3(2.5, 0.0, -9.0),
            new Vec3(2.5, 0.0, -9.0),
            false,
            0.0,
            0.0,
            new Vec3(-5.0, 0.0, -9.0),
            false,
            true,
            true,
            true
         ),
         new HeathFangLiveAimScenario.Case(
            "slope_stairs",
            slab(-3, 4, 0, 0, -9, -8, stair),
            new Vec3(-2.5, 0.0, -7.0),
            new Vec3(1.5, 0.5, -8.3),
            new Vec3(1.5, 0.5, -8.3),
            false,
            0.5,
            0.5,
            null,
            false,
            true,
            false,
            false
         ),
         new HeathFangLiveAimScenario.Case(
            "step_1b",
            slab(1, 5, 0, 0, -11, -6, stone),
            new Vec3(-2.0, 0.0, -8.5),
            new Vec3(2.5, 1.0, -8.5),
            new Vec3(2.5, 1.0, -8.5),
            false,
            1.0,
            1.0,
            null,
            false,
            true,
            false,
            true
         ),
         new HeathFangLiveAimScenario.Case(
            "ledge_2b",
            slab(-3, 4, 0, 1, -11, -7, stone),
            new Vec3(-1.5, 0.0, -5.5),
            new Vec3(1.5, 2.9, -9.0),
            new Vec3(1.5, 2.0, -9.0),
            false,
            2.0,
            2.0,
            null,
            false,
            true,
            false,
            true
         ),
         new HeathFangLiveAimScenario.Case(
            "low_air",
            List.of(),
            new Vec3(-2.0, 0.0, -8.5),
            new Vec3(1.5, 1.5, -8.5),
            new Vec3(1.5, 1.0, -8.5),
            true,
            1.0,
            0.0,
            null,
            false,
            true,
            false,
            false
         ),
         new HeathFangLiveAimScenario.Case(
            "post_lock_dodge_miss",
            List.of(),
            new Vec3(-2.0, 0.0, -9.0),
            new Vec3(1.5, 0.0, -9.0),
            new Vec3(1.5, 0.0, -9.0),
            false,
            0.0,
            0.0,
            null,
            true,
            false,
            false,
            false
         )
      );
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
         (mc, audit) -> {
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            this.saved = HageQa.onServer(
               mc,
               p -> new HeathFangLiveAimScenario.Saved(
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
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 3600.5 -60 3600.5");
      s.command("clear_old_husks", GAME, 0.2F, "kill @e[tag=clover_qa_fang_live]");
      s.action("equip", GAME, 0.3F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            if (!CloverStats.rollDone(p)) {
               CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
            }

            CloverStats.setLevel(p, 1);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
            return null;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> opt = mc.options.getSoundSourceOptionInstance(bus);
            this.savedVolumes.put(bus, (Double)opt.get());
            opt.set(bus == SoundSource.MASTER ? 1.0E-5 : 1.0);
         }
      });
      HageQa.drawBook(s, "heath", "heath");
      s.waitFor("sheets_warm", GAME, 0.0F, 15.0F, mc -> CloverMoveVfxRenderer.sheetsWarmForAudit());
      s.action(
         "check_warm",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.warmBeforeFirstCast = CloverMoveVfxRenderer.sheetsWarmForAudit();
            CloverVfxMove fangMove = CloverMoveVfxRenderer.move("heath_heavenly_ice_fang");
            int texCount = fangMove == null ? 0 : fangMove.textures().size();
            HageQa.result(
               audit,
               "sheets_warm_before_first_cast",
               this.warmBeforeFirstCast && texCount > 0,
               "sheetsWarm=" + this.warmBeforeFirstCast + ", fangTextures=" + texCount
            );
         }
      );
      List<HeathFangLiveAimScenario.Case> all = cases();

      for (int i = 0; i < all.size(); i++) {
         this.runCase(s, all.get(i), i);
      }

      s.action(
         "restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            Files.writeString(audit.output().resolve("heath-fang-live-aim.csv"), String.join("\n", this.rows) + "\n");
            HageQa.onServer(
               mc,
               p -> {
                  if (this.husk != null) {
                     this.husk.discard();
                     this.husk = null;
                  }

                  for (int ix = 0; ix < all.size(); ix++) {
                     place(p.level(), base(p.level(), ix), all.get(ix), true);
                  }

                  CloverHeathCombat.qaReset(p);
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

            this.savedVolumes.forEach((bus, val) -> mc.options.getSoundSourceOptionInstance(bus).set(val));
            mc.options.setCameraType(this.camera);
         }
      );
      s.done(GAME, 0.1F);
   }

   private static BlockPos base(ServerLevel level, int index) {
      int x = 3600 + 44 * index;
      int z = 3600;
      int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z) + 1;
      return new BlockPos(x, y, z);
   }

   private static void place(ServerLevel level, BlockPos at, HeathFangLiveAimScenario.Case c, boolean clear) {
      for (HeathFangLiveAimScenario.Block b : c.fixture()) {
         level.setBlock(at.offset(b.dx(), b.dy(), b.dz()), clear ? Blocks.AIR.defaultBlockState() : b.state(), 2);
      }
   }

   private void runCase(ClientAudit.Script s, HeathFangLiveAimScenario.Case c, int index) {
      if (index == 0) {
         this.rows.add("case,ok,aimEvents,maxGlide,lockAge,aimErrXZ,aimErrY,groundErr,damage,frost,lockSoundOk,eruptSoundOk");
      }

      s.action(c.name() + "_setup", GAME, 0.0F, (mc, audit) -> this.origin = HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();
         CloverHeathCombat.qaReset(p, this.husk);
         if (this.husk != null) {
            this.husk.discard();
            this.husk = null;
         }

         BlockPos at = base(level, index);
         place(level, at, c, false);
         Vec3 feet = new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
         float yaw = (float)Math.toDegrees(Math.atan2(-c.press().x, c.press().z));
         p.teleportTo(level, feet.x, feet.y, feet.z, Set.of(), yaw, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         CloverMana.fill(p);
         this.husk = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
         this.husk.setNoAi(true);
         this.husk.setNoGravity(c.airborne());
         this.husk.setPersistenceRequired();
         this.husk.addTag("clover_qa_fang_live");
         this.husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
         if (this.husk.getAttribute(Attributes.ARMOR) != null) {
            this.husk.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
         }

         this.husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
         this.husk.setHealth(200.0F);
         this.husk.snapTo(feet.x + c.enemyPos().x, feet.y + c.enemyPos().y, feet.z + c.enemyPos().z, 0.0F, 0.0F);
         level.addFreshEntity(this.husk);
         this.hpBefore = this.husk.getHealth();
         return feet;
      }));
      int[] steady = new int[]{0};
      s.waitFor(c.name() + "_aim_press", GAME, 0.2F, 10.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(c.press()), steady));
      s.action(c.name() + "_cast", GAME, 0.0F, (mc, audit) -> {
         CloverShoulderAim.resend(mc.player);
         HageQa.castPage(mc, "heath_heavenly_ice_fang");
      });
      long[] castStart = new long[]{-1L};
      s.waitForTicks(c.name() + "_wait_cast", GAME, 0.0F, 30, 5.0F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "heath_heavenly_ice_fang".equals(active.moveId()) && active.startTick() > this.lastCastStart) {
            for (CloverHeathEventPayload e : ClientHeathEffects.events(mc.player.getId(), active.startTick())) {
               if ("cast".equals(e.event())) {
                  castStart[0] = active.startTick();
                  this.lastCastStart = active.startTick();
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      });
      boolean[] dodged = new boolean[]{false};
      boolean[] shotLock = new boolean[]{false};
      boolean[] shotImpact = new boolean[]{false};
      int[] sweepStreak = new int[]{0};
      s.waitForTicks(c.name() + "_sweep_and_resolve", GAME, 0.0F, 50, 2.0F, mc -> {
         long age = mc.level.getGameTime() - castStart[0];
         if (age < 21L) {
            ShoulderAimScenario.aimAt(mc, this.origin.add(c.sweepTo()), sweepStreak, true);
            CloverShoulderAim.resend(mc.player);
         } else if (c.postLockFlick() != null && age <= 24L) {
            ShoulderAimScenario.aimAt(mc, this.origin.add(c.postLockFlick()), sweepStreak, true);
            CloverShoulderAim.resend(mc.player);
         }

         if (c.postLockDodge() && age >= 22L && !dodged[0]) {
            dodged[0] = true;

            try {
               HageQa.onServer(mc, p -> {
                  if (this.husk != null) {
                     this.husk.snapTo(this.origin.x + c.enemyPos().x + 4.5, this.origin.y + c.enemyPos().y, this.origin.z + c.enemyPos().z, 0.0F, 0.0F);
                  }

                  return null;
               });
            } catch (Exception var11) {
               throw new RuntimeException(var11);
            }
         }

         if (c.screenshot() && age == 21L && !shotLock[0]) {
            shotLock[0] = true;
            Screenshot.grab(mc.gameDirectory, "fang_live_" + c.name() + "_lock.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
         }

         if (c.screenshot() && age == 27L && !shotImpact[0]) {
            shotImpact[0] = true;
            Screenshot.grab(mc.gameDirectory, "fang_live_" + c.name() + "_impact.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
         }

         return age >= 33L;
      });
      s.action(
         c.name() + "_verify",
         GAME,
         0.0F,
         (mc, audit) -> {
            int casterId = mc.player.getId();
            long start = castStart[0];
            List<CloverHeathEventPayload> evs = ClientHeathEffects.events(casterId, start);
            CloverHeathEventPayload castEv = null;
            CloverHeathEventPayload lockEv = null;
            int aimCount = 0;
            double maxGlide = 0.0;
            Vec3 prevAim = null;
            long prevTick = -1L;

            for (CloverHeathEventPayload e : evs) {
               if ("cast".equals(e.event())) {
                  castEv = e;
                  prevAim = e.pos();
                  prevTick = e.start();
               } else if ("aim".equals(e.event())) {
                  aimCount++;
                  if (prevAim != null) {
                     long dt = Math.max(1L, e.tick() - prevTick);
                     double step = Math.hypot(e.pos().x - prevAim.x, e.pos().z - prevAim.z) / dt;
                     if (step > maxGlide) {
                        maxGlide = step;
                     }
                  }

                  prevAim = e.pos();
                  prevTick = e.tick();
               } else if ("lock".equals(e.event())) {
                  lockEv = e;
               }
            }

            long lockAge = lockEv == null ? -1L : lockEv.tick() - start;
            Vec3 lockedAim = lockEv == null ? Vec3.ZERO : lockEv.pos();
            double lockedGround = lockEv == null ? Double.NaN : lockEv.value();
            double aimErrXZ = Math.hypot(lockedAim.x - (this.origin.x + c.sweepTo().x), lockedAim.z - (this.origin.z + c.sweepTo().z));
            double aimErrY = Math.abs(lockedAim.y - (this.origin.y + c.expectAimY()));
            double groundErr = Math.abs(lockedGround - (this.origin.y + c.expectGroundY()));
            double[] serverRes = HageQa.onServer(mc, p -> {
               double dmgx = this.husk == null ? 0.0 : this.hpBefore - this.husk.getHealth();
               int frostx = this.husk == null ? 0 : CloverHeathCombat.qaFrostStacks(this.husk);
               boolean hitFlagx = this.husk != null && CloverHeathCombat.qaFangHit(p, this.husk);
               return new double[]{dmgx, frostx, hitFlagx ? 1.0 : 0.0};
            });
            double dmg = serverRes[0];
            int frost = (int)serverRes[1];
            boolean hitFlag = serverRes[2] > 0.5;
            boolean lockSoundOk = true;
            boolean eruptSoundOk = true;
            String audioDetail = "";
            if (c.checkAudio()) {
               boolean lockDecoded = ClientHeathEffects.decoded(casterId, start, "heath/heath_fang_lock");
               Vec3 lockPos = ClientHeathEffects.playedPos(casterId, start, "heath/heath_fang_lock");
               Vec3 eruptPos = ClientHeathEffects.playedPos(casterId, start, "heath/heath_fang_eruption");
               double lockDist = lockPos == null ? 999.0 : lockPos.distanceTo(lockedAim);
               double eruptDist = eruptPos == null ? 999.0 : eruptPos.distanceTo(lockedAim);
               double lockFromPress = lockPos != null && castEv != null ? lockPos.distanceTo(castEv.pos()) : 0.0;
               lockSoundOk = lockDecoded && lockDist <= 0.25 && lockFromPress >= 2.5;
               eruptSoundOk = eruptPos != null && eruptDist <= 0.25;
               audioDetail = String.format(
                  Locale.ROOT, " lockDecoded=%b lockDist=%.2f lockFromPress=%.2f eruptDist=%.2f", lockDecoded, lockDist, lockFromPress, eruptDist
               );
            }

            CloverHeathSource.FangVisual vis = CloverHeathSource.qaFang(casterId, start);
            boolean visOwnOk = vis != null && vis.own();
            boolean glideOk = aimCount >= 2 && maxGlide <= 0.605;
            boolean lockOk = lockEv != null && lockAge == 21L && aimErrXZ <= 0.75 && aimErrY <= 0.15 && groundErr <= 0.15;
            boolean hitOk = c.expectHit() ? hitFlag && dmg >= 8.5 && frost == 1 : !hitFlag && dmg < 0.01 && frost == 0;
            boolean ok = glideOk && lockOk && hitOk && lockSoundOk && eruptSoundOk && visOwnOk;
            String detail = String.format(
               Locale.ROOT,
               "aimEvents=%d maxGlide=%.3f lockAge=%d aimErrXZ=%.2f aimErrY=%.2f groundErr=%.2f hit=%b dmg=%.2f frost=%d visOwn=%b%s",
               aimCount,
               maxGlide,
               lockAge,
               aimErrXZ,
               aimErrY,
               groundErr,
               hitFlag,
               dmg,
               frost,
               visOwnOk,
               audioDetail
            );
            this.rows
               .add(
                  String.format(
                     Locale.ROOT,
                     "%s,%b,%d,%.3f,%d,%.3f,%.3f,%.3f,%.2f,%d,%b,%b",
                     c.name(),
                     ok,
                     aimCount,
                     maxGlide,
                     lockAge,
                     aimErrXZ,
                     aimErrY,
                     groundErr,
                     dmg,
                     frost,
                     lockSoundOk,
                     eruptSoundOk
                  )
               );
            HageQa.result(audit, c.name(), ok, detail);
         }
      );
   }

   private record Block(int dx, int dy, int dz, BlockState state) {
   }

   private record Case(
      String name,
      List<HeathFangLiveAimScenario.Block> fixture,
      Vec3 press,
      Vec3 sweepTo,
      Vec3 enemyPos,
      boolean airborne,
      double expectAimY,
      double expectGroundY,
      Vec3 postLockFlick,
      boolean postLockDodge,
      boolean expectHit,
      boolean checkAudio,
      boolean screenshot
   ) {
   }

   private record Saved(ResourceKey<Level> level, Vec3 at, float yaw, float pitch, GameType mode, int slot, ItemStack bookSlot, double mana) {
   }
}
