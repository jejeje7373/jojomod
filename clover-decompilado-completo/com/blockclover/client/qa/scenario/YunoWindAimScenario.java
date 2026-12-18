package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class YunoWindAimScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MOVE = "yuno_crescent_kamaitachi";
   private static final int SITE = 2963;
   private static final int COUNT = 5;
   private static final float[] TURN = new float[]{17.0F, -16.0F, 10.0F, -12.0F};
   private final AtomicReferenceArray<YunoWindAimScenario.Release> releases = new AtomicReferenceArray<>(5);
   private final YunoWindAimScenario.Line[] lines = new YunoWindAimScenario.Line[5];
   private final int[] samples = new int[5];
   private final List<BlockPos> wall = new ArrayList<>();
   private final Consumer<Post> serverTick = this::sampleCrosshair;
   private final Consumer<net.neoforged.neoforge.client.event.RenderFrameEvent.Post> render = this::sampleFrame;
   private volatile UUID actor;
   private ClientAudit.Script audit;
   private CloverMoveSpace fixed;
   private CameraType oldCamera;
   private CloverClientConfig.Framing oldFrame;
   private int oldFov;
   private boolean oldBattle;
   private boolean observing;
   private boolean volley;
   private boolean charge;
   private boolean third;
   private boolean first;
   private long start;
   private int captures;
   private int chargeTick = -1;
   private double transformError;
   private double rayError;
   private double drift;
   private Mob dummy;
   private ItemStack oldHand;
   private CloverPlayerGrimoire oldBooks;
   private GameType oldMode;
   private double oldMana;

   @Override
   public String description() {
      return "Yuno key 2 under live shoulder aim while strafing, all five blade rays, and Tornado book aura in both views";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null;
      });
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("daylight", GAME, 0.0F, "weather clear");
      s.command("allow_husk", GAME, 0.0F, "difficulty normal");
      s.command("range", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2963.5 -60 2963.5");
      s.action("wind_edition", GAME, 0.4F, (mc, log) -> {
         this.oldCamera = mc.options.getCameraType();
         this.oldFov = (Integer)mc.options.fov().get();
         this.oldFrame = CloverClientConfig.savedFraming();
         this.oldBattle = BattleMode.on();
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.fov().set(64);
         this.actor = HageQa.onServer(mc, this::stage);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, this.serverTick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, this.render);
         this.observing = true;
      });
      HageQa.drawBook(s, "wind", "yuno");
      int[] steady = new int[]{0};
      s.waitFor("off_centre_on_husk", GAME, 0.4F, 10.0F, mc -> {
         Entity target = mc.level.getEntity(this.dummy.getId());
         return target != null && CloverShoulderAim.active(mc.player) && ShoulderAimScenario.aimAt(mc, target.position().add(0.21, 1.2, -0.3), steady);
      });
      s.action("key_two", GAME, 0.0F, (mc, log) -> {
         HageQa.result(s, "key_2", HageQa.page(mc, "yuno_crescent_kamaitachi") == 1, "yuno_crescent_kamaitachi");
         HageQa.castPage(mc, 1);
      });
      s.waitFor("begin_strafe", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "yuno_crescent_kamaitachi".equals(cast.moveId())) {
            this.start = cast.startTick();
            if (mc.level.getGameTime() - this.start < 11L) {
               return false;
            } else {
               mc.options.keyRight.setDown(true);
               this.volley = true;
               return true;
            }
         } else {
            return false;
         }
      });
      s.waitFor("through_last_impact", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() >= this.start + 36L);
      s.action("measure", GAME, 0.0F, (mc, log) -> {
         this.volley = false;
         mc.options.keyRight.setDown(false);
         this.report();
      });
      s.waitFor(
         "hands_free",
         GAME,
         0.0F,
         9.0F,
         mc -> mc.level.getGameTime() > this.start + CloverCastRules.cooldownTicks(Objects.requireNonNull(CloverGrimoires.move("yuno_crescent_kamaitachi")))
            && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
      );
      s.action("turn_away_from_range", GAME, 0.0F, (mc, log) -> {
         mc.player.setYRot(180.0F);
         mc.player.setXRot(9.0F);
         mc.options.fov().set(70);
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
      });
      s.action("tornado", GAME, 0.65F, (mc, log) -> {
         this.charge = true;
         HageQa.castPage(mc, "yuno_towering_tornado");
      });
      s.action(
         "tornado_input",
         GAME,
         0.4F,
         (mc, log) -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            this.audit
               .log(
                  "Tornado key "
                     + (HageQa.page(mc, "yuno_towering_tornado") + 1)
                     + " battle mode "
                     + BattleMode.on()
                     + " cast "
                     + (cast == null ? "none" : cast.moveId())
               );
            if (cast == null || !"yuno_towering_tornado".equals(cast.moveId())) {
               this.audit.captureFrame(mc, "cast_diagnostic");
            }
         }
      );
      s.waitFor("tornado_cast_started", GAME, 0.0F, 2.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && "yuno_towering_tornado".equals(cast.moveId());
      });
      s.waitFor("wind_charge_views", GAME, 0.0F, 5.0F, mc -> this.third && this.first);
      s.action("restore", GAME, 0.25F, (mc, log) -> this.cleanup(mc));
      s.done(GAME, 0.45F);
   }

   private UUID stage(ServerPlayer p) {
      this.oldHand = p.getMainHandItem().copy();
      this.oldBooks = CloverPlayerGrimoire.of(p);
      this.oldMode = p.gameMode();
      this.oldMana = CloverMana.current(p);
      p.setGameMode(GameType.SURVIVAL);
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("yuno_grimoire"))));
      CloverPlayerGrimoire.bind(p, CloverGrimoires.book("yuno"));
      CloverMana.fill(p);
      ServerLevel level = p.level();
      int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 2963, 2963);
      p.teleportTo(level, 2963.5, y, 2963.5, Set.of(), 0.0F, -16.0F, true);

      for (int x = -10; x <= 6; x++) {
         for (int dy = 0; dy < 4; dy++) {
            BlockPos pos = new BlockPos(2963 + x, y + dy, 2974);
            if (level.isEmptyBlock(pos)) {
               this.wall.add(pos);
               level.setBlockAndUpdate(pos, (x % 3 == 0 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_PLANKS).defaultBlockState());
            }
         }
      }

      this.dummy = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (this.dummy == null) {
         throw new IllegalStateException("Wind QA needs an enabled husk target");
      } else {
         this.dummy.setNoAi(true);
         this.dummy.setPersistenceRequired();
         this.dummy.snapTo(p.getX() - 1.5, y, p.getZ() + 8.0, 180.0F, 0.0F);
         level.addFreshEntity(this.dummy);
         return p.getUUID();
      }
   }

   private void sampleCrosshair(Post event) {
      ServerPlayer p = event.getServer().getPlayerList().getPlayer(this.actor);
      if (p != null) {
         CloverCastService.Running cast = CloverCastService.casting(p);
         if (cast != null && "yuno_crescent_kamaitachi".equals(cast.moveId())) {
            long now = p.level().getGameTime();

            for (int n = 0; n < 5; n++) {
               if (now == cast.launchTick() + YunoCrescentKamaitachiMotion.launchOf(n)) {
                  this.releases
                     .compareAndSet(
                        n, null, new YunoWindAimScenario.Release(cast.startTick(), (int)(now - cast.startTick()), p.position(), CloverAimServer.aimPoint(p))
                     );
               }
            }
         }
      }
   }

   private void sampleFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         if (this.charge) {
            this.sampleAura(mc);
         }

         if (this.volley) {
            int id = mc.player.getId();
            CloverActiveCasts.Cast cast = CloverActiveCasts.get(id, this.start, "yuno_crescent_kamaitachi");
            if (cast != null && cast.source() instanceof CloverYunoCrescentSource source) {
               CloverMoveSpace var15 = new CloverMoveSpace(cast.x(), cast.groundY(), cast.z(), cast.yaw());
               if (this.fixed == null) {
                  this.fixed = var15;
               }

               if (!var15.equals(this.fixed)) {
                  this.transformError = Double.POSITIVE_INFINITY;
               }

               for (int n = 0; n < 5; n++) {
                  YunoCrescentKamaitachiMotion.Shot shot = source.crescentShot(n);
                  Vec3 from = CloverYunoCrescentSource.origin(id, this.start, n);
                  Vec3 to = CloverYunoCrescentSource.end(id, this.start, n);
                  if (shot != null && from != null && to != null) {
                     Vec3 dir = to.subtract(from).normalize();
                     if (this.lines[n] == null) {
                        this.lines[n] = new YunoWindAimScenario.Line(from, dir);
                     }

                     YunoWindAimScenario.Line sent = this.lines[n];
                     this.drift = Math.max(this.drift, Math.max(from.distanceTo(sent.from()), dir.distanceTo(sent.direction())));
                     double[] end = (double[])shot.origin().clone();

                     for (int k = 0; k < 3; k++) {
                        end[k] += shot.direction()[k] * shot.reach();
                     }

                     this.transformError = Math.max(
                        this.transformError, Math.max(from.distanceTo(world(var15, shot.origin())), to.distanceTo(world(var15, end)))
                     );
                     this.samples[n]++;
                  }
               }

               if (this.captures < TURN.length) {
                  YunoWindAimScenario.Release r = this.releases.get(this.captures);
                  if (r != null && this.lines[this.captures] != null && (this.captures != 3 || this.lines[4] != null)) {
                     double tick = cast.tick(mc.level.getGameTime(), mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
                     if (!(tick < r.tick() + 1)) {
                        String name = this.captures == 3 ? "blades_4_5" : "blade_" + (this.captures + 1);
                        this.audit.captureFrame(mc, name);
                        this.audit.log(name + " frame " + tick + " shoulder " + CloverShoulderAim.target(mc.player, 1.0F));
                        mc.player.setYRot(TURN[this.captures++]);
                     }
                  }
               }
            }
         }
      }
   }

   private static Vec3 world(CloverMoveSpace space, double[] local) {
      double[] p = space.toWorld(local);
      return new Vec3(p[0], p[1], p[2]);
   }

   private void report() {
      HageQa.result(this.audit, "four_throws", this.captures == 4, this.captures + " release frames (final crossed pair together)");

      for (int n = 0; n < 5; n++) {
         YunoWindAimScenario.Release r = this.releases.get(n);
         YunoWindAimScenario.Line shot = this.lines[n];
         if (r != null && shot != null && r.target() != null && r.start() == this.start) {
            Vec3 offset = r.target().subtract(shot.from());
            double miss = offset.cross(shot.direction()).length();
            this.rayError = Math.max(this.rayError, miss);
            HageQa.result(
               this.audit,
               "blade_" + (n + 1) + "_launch_aim",
               miss < 0.025 && offset.dot(shot.direction()) > 0.0 && this.samples[n] >= 2,
               String.format(
                  Locale.ROOT, "%d frames, tick %d, feet %s, target %s, ray %s, error %.6f blocks", this.samples[n], r.tick(), r.feet(), r.target(), shot, miss
               )
            );
            if (n > 0 && n < 4 && this.releases.get(n - 1) != null && this.releases.get(n - 1).target() != null) {
               YunoWindAimScenario.Release prev = this.releases.get(n - 1);
               HageQa.result(
                  this.audit,
                  "moving_turn_" + n,
                  prev.feet().x - r.feet().x > 0.1 && r.target().distanceTo(prev.target()) > 1.0,
                  "strafe " + (prev.feet().x - r.feet().x) + ", target spacing " + r.target().distanceTo(prev.target())
               );
            }
         } else {
            this.audit.fail("Missing shoulder aim or blade " + n + " at " + r);
         }
      }

      HageQa.result(this.audit, "no_steering", this.drift < 1.0E-5, "largest change to launch origin or direction " + this.drift);
      HageQa.result(
         this.audit,
         "fixed_vfx_space",
         this.fixed != null && this.transformError < 1.0E-5,
         "max render error " + this.transformError + ", max crosshair error " + this.rayError
      );
   }

   private void sampleAura(Minecraft mc) {
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
      if (cast != null && "yuno_towering_tornado".equals(cast.moveId())) {
         CloverBookAuraPose pose = CloverBookAura.lastDrawn(mc.player.getId());
         int age = (int)(mc.level.getGameTime() - cast.startTick());
         if (this.chargeTick != age && (age == 10 || age == 16 || age == 20 || age == 24)) {
            this.chargeTick = age;
            this.audit
               .log(
                  "Tornado age "
                     + age
                     + " book "
                     + CloverBookFloatRenderer.drawn(mc.player.getId())
                     + " aura "
                     + (pose == null ? "absent" : pose.element() + " " + pose.strength() + " tick " + pose.tick() + " first person " + pose.firstPerson())
               );
            if (age == 24 && !this.first) {
               this.audit.captureFrame(mc, "charge_diagnostic");
            }
         }

         if (pose != null
            && pose.firstPerson() == this.third
            && !(pose.tick() < (this.third ? 19 : 15))
            && !(pose.tick() >= 23.0F)
            && "wind".equals(pose.element())
            && !pose.foilOnly()
            && !(pose.strength() <= 0.45)) {
            String name = this.third ? "wind_book_first" : "wind_book_third";
            this.audit.captureFrame(mc, name);
            HageQa.result(this.audit, name, pose.surfaces().size() >= 2, "tick " + pose.tick() + ", wind strength " + pose.strength());
            if (this.third) {
               this.first = true;
               this.charge = false;
            } else {
               this.third = true;
               mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
         }
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.observing) {
         this.observing = false;
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.render);
         mc.options.keyRight.setDown(false);
         mc.options.setCameraType(this.oldCamera);
         mc.options.fov().set(this.oldFov);
         CloverClientConfig.saveFraming(this.oldFrame);
         CloverTaskCamera.setQaAllowFirstPerson(false);
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         try {
            HageQa.onServer(mc, p -> {
               CloverCastService.cancel(p);
               this.dummy.discard();
               this.wall.forEach(pos -> p.level().removeBlock(pos, false));
               p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
               p.setGameMode(this.oldMode);
               CloverMana.set(p, this.oldMana);
               CloverPages.refresh(p);
               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Wind QA cleanup failed", var3);
         }
      }
   }

   private record Line(Vec3 from, Vec3 direction) {
   }

   private record Release(long start, int tick, Vec3 feet, Vec3 target) {
   }
}
