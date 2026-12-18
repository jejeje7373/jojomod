package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RelicScrollCastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SCROLL = "scroll_crimson_meteor";
   private static final int HOME_X = 1340;
   private static final int HOME_Z = -1288;
   private static final int IMPACT = 56;
   private Mob husk;
   private Vec3 huskBody = Vec3.ZERO;
   private final int[] aimStreak = new int[]{0};
   private long castStart = Long.MIN_VALUE;
   private long releasedAge = -1L;
   private int sentBefore;

   @Override
   public String description() {
      return "Scroll cast path: Crimson Meteor spends one scroll at release, sets the slot cooldown, refuses during it, keeps the scroll when interrupted";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static RelicScrollCastScenario.Probe probe(Minecraft mc) {
      try {
         return HageQa.onServer(
            mc,
            p -> {
               long now = p.level().getServer().overworld().getGameTime();
               CloverCastService.Running running = CloverCastService.casting(p);
               int count = RelicService.get(p).count("scroll_crimson_meteor");
               return new RelicScrollCastScenario.Probe(
                  count,
                  RelicService.get(p).isReady(Slot.SCROLL, now),
                  now,
                  running == null ? null : running.slot(),
                  running == null ? Long.MIN_VALUE : running.startTick()
               );
            }
         );
      } catch (Exception var2) {
         throw new IllegalStateException(var2);
      }
   }

   private void press(ClientAudit.Script s, String name, float at) {
      s.action(name, GAME, at, (mc, audit) -> {
         this.sentBefore = RelicKeys.sent();
         ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL);
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] n = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze",
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamemode adventure @p",
         "clear @p",
         "effect give @p minecraft:resistance 600 4 true"
      }) {
         s.command("stage_" + n[0]++, GAME, 0.3F, c);
      }

      s.action("arena", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(83, -81).getHeight(Types.MOTION_BLOCKING, 1340, -1288) + 1;

         for (int x = 1330; x <= 1350; x++) {
            for (int z = -1292; z <= -1272; z++) {
               level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

               for (int h = 0; h < 6; h++) {
                  level.setBlockAndUpdate(new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
               }
            }
         }

         p.teleportTo(level, 1340.5, y, -1287.5, Set.of(), 0.0F, 14.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         this.husk = spawnHusk(p, 1340.5, y, -1279.5);
         this.huskBody = new Vec3(1340.5, y + 0.9, -1279.5);
         RelicService.set(p, RelicState.EMPTY.grant("scroll_crimson_meteor", 2).equip(Slot.SCROLL, "scroll_crimson_meteor"));
         return null;
      }));
      s.action("shoulder", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.waitFor(
         "client_has_scrolls",
         GAME,
         0.3F,
         10.0F,
         mc -> RelicClientState.scrollCount("scroll_crimson_meteor") == 2
            && "scroll_crimson_meteor".equals(RelicClientState.equippedScroll())
            && mc.player.onGround()
      );
      s.waitFor("aim_at_husk", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.huskBody, this.aimStreak));
      this.press(s, "press_cast", 0.5F);
      s.waitForTicks("cast_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         if (p.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = p.start();
            return true;
         }
      });
      s.check("key_sent_once", GAME, 0.0F, mc -> RelicKeys.sent() == this.sentBefore + 1);
      s.check("reserved_not_spent", GAME, 0.0F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         return p.count() == 2 && p.ready();
      });
      s.waitForTicks("released", GAME, 0.0F, 60, 8.0F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         if (p.count() != 1) {
            return false;
         } else {
            this.releasedAge = p.now() - this.castStart;
            return true;
         }
      });
      s.check("spent_at_launch_beat", GAME, 0.0F, mc -> {
         s.log("scroll spent at cast age " + this.releasedAge);
         return this.releasedAge >= 32L && this.releasedAge <= 33L;
      });
      s.check("slot_cooldown_set", GAME, 0.0F, mc -> !probe(mc).ready());
      s.waitForTicks("impact_beat", GAME, 0.0F, 40, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 56L);
      s.capture("impact_shoulder", GAME, 0.0F);
      s.waitForTicks("hit_landed", GAME, 0.0F, 20, 4.0F, mc -> this.husk != null && (this.husk.getHealth() <= 90.0F || !this.husk.isAlive()));
      s.action(
         "husk_log",
         GAME,
         0.0F,
         (mc, a) -> a.log(String.format(Locale.ROOT, "husk health %.1f of 100 at cast age %d", this.husk.getHealth(), mc.level.getGameTime() - this.castStart))
      );
      s.check("client_count_one", GAME, 0.3F, mc -> RelicClientState.scrollCount("scroll_crimson_meteor") == 1);
      s.waitForTicks("cast_over", GAME, 0.0F, 200, 15.0F, mc -> probe(mc).casting() == null);
      this.press(s, "press_cooling", 0.2F);
      s.waitForTicks("cooldown_refused", GAME, 0.0F, 40, 6.0F, mc -> RelicKeys.sent() == this.sentBefore + 1 && QuestHud.hasLiveToastKind("blocked"));
      s.check("refused_nothing_started", GAME, 0.3F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         return p.casting() == null && p.count() == 1;
      });
      s.action("cooldown_reset", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
         return null;
      }));
      s.waitFor("ready_again", GAME, 0.1F, 12.0F, mc -> probe(mc).ready() && !QuestHud.hasLiveToastKind("blocked"));
      this.press(s, "press_to_interrupt", 0.2F);
      s.waitForTicks("second_cast_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         if (p.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = p.start();
            return true;
         }
      });
      s.waitForTicks("wind_up", GAME, 0.0F, 20, 4.0F, mc -> mc.level.getGameTime() - this.castStart >= 12L);
      s.action("interrupt", GAME, 0.0F, (mc, a) -> {
         boolean dropped = HageQa.onServer(mc, CloverCastService::cancel);
         if (!dropped) {
            a.fail("the shared interrupt did not drop the relic wind-up");
         }
      });
      s.waitForTicks("past_launch_beat", GAME, 0.0F, 40, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 40L);
      s.check("interrupted_keeps_scroll", GAME, 0.0F, mc -> {
         RelicScrollCastScenario.Probe p = probe(mc);
         s.log("after interrupt: count " + p.count() + ", ready " + p.ready() + ", casting " + p.casting());
         return p.count() == 1 && p.ready() && p.casting() == null;
      });
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private static Mob spawnHusk(ServerPlayer p, double x, double y, double z) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      return m;
   }

   @Override
   public void cleanup(Minecraft mc) {
      Mob m = this.husk;
      this.husk = null;
      if (m != null && mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(m::discard);
      }
   }

   private record Probe(int count, boolean ready, long now, @Nullable Slot casting, long start) {
   }
}
