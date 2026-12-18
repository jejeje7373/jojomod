package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class HeathFangHitboxScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2648;
   private static final double HALF = 0.3;
   private static final double WALK = 0.21585000000000001;
   private static final double SPRINT = 0.2806;
   private final List<HeathFangHitboxScenario.Frame> frames = new ArrayList<>();
   private final List<Long> damage = new ArrayList<>();
   private HeathFangHitboxScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private Vec3 origin;
   private Mob husk;
   private volatile HeathFangHitboxScenario.Case current;
   private volatile Vec3 foot;
   private volatile Vec3 aim;
   private volatile float yaw;
   private volatile long start = -1L;
   private volatile long impact = -1L;
   private volatile long last = -1L;
   private final Consumer<Pre> tick = event -> this.drive();
   private final Consumer<Post> hurt = event -> {
      if (this.husk != null && event.getEntity() == this.husk && event.getSource().getEntity() instanceof ServerPlayer) {
         this.damage.add(this.husk.level().getGameTime());
      }
   };

   @Override
   public String description() {
      return "Heavenly Ice Fang hit volume and active window: edges, movers, airborne, near miss";
   }

   private static List<HeathFangHitboxScenario.Case> cases() {
      double[] right = new double[]{Double.NEGATIVE_INFINITY, 0.0};
      double[] left = new double[]{Double.POSITIVE_INFINITY, 0.0};

      for (double[][] slice : CloverHeathGeometry.DATA.fangSlices()) {
         for (int i = 1; i < slice.length; i++) {
            if (slice[i][0] > right[0]) {
               right = slice[i];
            }

            if (slice[i][0] < left[0]) {
               left = slice[i];
            }
         }
      }

      Vec3 still = Vec3.ZERO;
      return List.of(
         new HeathFangHitboxScenario.Case("centre", 1, true, new Vec3(0.0, 0.0, -1.35), still),
         new HeathFangHitboxScenario.Case("edge_inside", 1, true, new Vec3(right[0] + 0.3 - 0.1, 0.0, right[1]), still),
         new HeathFangHitboxScenario.Case("edge_outside", 0, false, new Vec3(right[0] + 0.3 + 0.15, 0.0, right[1]), still),
         new HeathFangHitboxScenario.Case("walk_in", 1, true, new Vec3(left[0] - 0.3 - 0.1, 0.0, left[1]), new Vec3(0.21585000000000001, 0.0, 0.0)),
         new HeathFangHitboxScenario.Case("sprint_in", 1, true, new Vec3(left[0] - 0.3 - 0.25, 0.0, left[1]), new Vec3(0.2806, 0.0, 0.0)),
         new HeathFangHitboxScenario.Case("sprint_across", 1, true, new Vec3(-0.8418000000000001, 0.0, -1.35), new Vec3(0.2806, 0.0, 0.0)),
         new HeathFangHitboxScenario.Case("airborne", 1, false, new Vec3(0.0, 2.2, -1.35), still),
         new HeathFangHitboxScenario.Case("near_miss_walk", 0, false, new Vec3(right[0] + 0.3 + 0.25, 0.0, 1.5), new Vec3(0.0, 0.0, -0.21585000000000001))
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
               p -> new HeathFangHitboxScenario.Saved(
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
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2648.5 -60 2648.5");
      s.command("old_husks", GAME, 0.2F, "kill @e[tag=clover_qa_fang]");
      s.action("equip", GAME, 0.3F, (mc, audit) -> {
         this.origin = HageQa.onServer(mc, p -> {
            int y = p.level().getChunk(165, 165).getHeight(Types.MOTION_BLOCKING, 2648, 2648) + 1;
            Vec3 at = new Vec3(2648.5, y, 2648.5);
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
            this.husk = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            this.husk.setNoAi(true);
            this.husk.setNoGravity(true);
            this.husk.setPersistenceRequired();
            this.husk.addTag("clover_qa_fang");
            this.husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
            this.husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            this.husk.setHealth(500.0F);
            this.husk.snapTo(at.x + 6.0, at.y, at.z - 6.0, 0.0F, 0.0F);
            p.level().addFreshEntity(this.husk);
            return at;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(Pre.class, this.tick);
         NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
      });
      HageQa.drawBook(s, "heath", "heath");

      for (HeathFangHitboxScenario.Case c : cases()) {
         this.run(s, c);
      }

      s.action(
         "restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            NeoForge.EVENT_BUS.unregister(this.tick);
            NeoForge.EVENT_BUS.unregister(this.hurt);
            HageQa.onServer(
               mc,
               p -> {
                  if (this.husk != null) {
                     this.husk.discard();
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
         }
      );
      s.done(GAME, 0.1F);
   }

   private void run(ClientAudit.Script s, HeathFangHitboxScenario.Case c) {
      s.waitFor(c.name() + "_page_ready", GAME, 0.0F, 30.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) == 0.0F);
      s.action(c.name() + "_mark", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         CloverMana.fill(p);
         this.current = null;
         this.start = this.impact = -1L;
         this.frames.clear();
         this.damage.clear();
         this.husk.setHealth(500.0F);
         this.husk.snapTo(this.origin.x + 6.0, this.origin.y, this.origin.z - 6.0, 0.0F, 0.0F);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(c.name() + "_aim", GAME, 0.1F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(0.0, 0.02, 8.0), steady));
      s.action(c.name() + "_battle_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "heath_heavenly_ice_fang"));
      s.waitFor(c.name() + "_cast", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "heath_heavenly_ice_fang".equals(active.moveId()) && active.startTick() > this.last) {
            for (CloverHeathEventPayload e : ClientHeathEffects.events(mc.player.getId(), active.startTick())) {
               if ("cast".equals(e.event())) {
                  Vec3 ground = new Vec3(e.origin().x, e.pos().y, e.origin().z);
                  this.aim = e.pos();
                  this.yaw = e.yaw();
                  this.foot = CloverHeathGeometry.world(ground, this.yaw, CloverHeathGeometry.fangFoot(CloverHeathGeometry.local(ground, this.yaw, this.aim)));
                  this.start = this.last = e.start();
                  this.impact = this.start + CloverHeathKit.page("heath_heavenly_ice_fang").beat("impact");
                  this.current = c;
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      });
      s.waitFor(c.name() + "_trace", GAME, 0.0F, 5.0F, mc -> this.impact > 0L && mc.level.getGameTime() > this.impact + 10L);
      s.action(c.name() + "_evidence", GAME, 0.0F, (mc, audit) -> {
         int huskId = this.husk.getId();
         boolean lifted = ClientHeathEffects.events(mc.player.getId(), this.start).stream().anyMatch(e -> "lift".equals(e.event()) && e.targetId() == huskId);
         String csv = HageQa.onServer(mc, p -> {
            this.current = null;
            return this.report(audit, c, lifted);
         });
      });
   }

   private void drive() {
      HeathFangHitboxScenario.Case c = this.current;
      if (c != null && this.husk != null && this.impact >= 0L) {
         long now = this.husk.level().getGameTime() + 1L;
         if (now <= this.impact + 10L) {
            Vec3 local = c.start().add(c.velocity().scale(now - this.impact));
            Vec3 at = CloverHeathGeometry.world(this.foot, this.yaw, local);
            this.husk.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
            this.husk.setDeltaMovement(Vec3.ZERO);
            Vec3 groundOrigin = new Vec3(this.origin.x, this.foot.y, this.origin.z);
            Vec3 localAim = CloverHeathGeometry.local(groundOrigin, this.yaw, this.aim);
            Vec3 feet = CloverHeathGeometry.local(groundOrigin, this.yaw, at);
            boolean old = now == this.impact
               && CloverHeathGeometry.fang(
                  new Vec3(localAim.x, this.aim.y - this.foot.y, localAim.z),
                  new Vec3(feet.x, at.y - this.foot.y, feet.z),
                  this.husk.getBbHeight(),
                  this.husk.getBbWidth() / 2.0F
               );
            this.frames.add(new HeathFangHitboxScenario.Frame(now, local, CloverHeathGeometry.eruption(this.foot, this.yaw, this.husk.getBoundingBox()), old));
         }
      }
   }

   private String report(ClientAudit.Script audit, HeathFangHitboxScenario.Case c, boolean lifted) {
      int active = CloverHeathGeometry.DATA.fangActive();
      List<HeathFangHitboxScenario.Frame> window = this.frames.stream().filter(f -> f.tick() >= this.impact && f.tick() < this.impact + active).toList();
      boolean drawn = window.stream().anyMatch(HeathFangHitboxScenario.Frame::drawn);
      boolean old = window.stream().anyMatch(HeathFangHitboxScenario.Frame::old);
      long firstDrawn = window.stream().filter(HeathFangHitboxScenario.Frame::drawn).mapToLong(f -> f.tick() - this.impact).min().orElse(-1L);
      List<Long> ages = this.damage.stream().map(t -> t - this.impact).toList();
      StringBuilder csv = new StringBuilder("tick,age,local_x,local_y,local_z,in_drawn_eruption,old_rule_hit,server_damage\n");

      for (HeathFangHitboxScenario.Frame f : this.frames) {
         if (Math.abs(f.tick() - this.impact - 1.5) <= 3.0) {
            audit.log(
               String.format(
                  Locale.ROOT,
                  "  %s age %d local (%.3f, %.3f, %.3f) drawn=%b old=%b damage=%b",
                  c.name(),
                  f.tick() - this.impact,
                  f.local().x,
                  f.local().y,
                  f.local().z,
                  f.drawn(),
                  f.old(),
                  this.damage.contains(f.tick())
               )
            );
         }
      }

      for (HeathFangHitboxScenario.Frame fx : this.frames) {
         csv.append(
            String.format(
               Locale.ROOT,
               "%d,%d,%.3f,%.3f,%.3f,%b,%b,%b%n",
               fx.tick(),
               fx.tick() - this.impact,
               fx.local().x,
               fx.local().y,
               fx.local().z,
               fx.drawn(),
               fx.old(),
               this.damage.contains(fx.tick())
            )
         );
      }

      String detail = String.format(
         Locale.ROOT,
         "cast=%d impact=%d foot=%s yaw=%.1f server hit ages=%s drawn-in-window=%b (first age %d) old-rule=%s lift=%b",
         this.start,
         this.impact,
         this.foot,
         this.yaw,
         ages,
         drawn,
         firstDrawn,
         old ? "HIT" : "miss",
         lifted
      );
      boolean timed = ages.stream().allMatch(a -> a >= 0L && a < active);
      HageQa.result(audit, c.name(), ages.size() == c.hits() && timed && drawn == c.hits() > 0 && lifted == c.lift(), detail);
      return csv.toString();
   }

   private record Case(String name, int hits, boolean lift, Vec3 start, Vec3 velocity) {
   }

   private record Frame(long tick, Vec3 local, boolean drawn, boolean old) {
   }

   private record Saved(ResourceKey<Level> level, Vec3 at, float yaw, float pitch, GameType mode, int slot, ItemStack bookSlot, double mana) {
   }
}
