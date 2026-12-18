package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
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

public final class RelicLineScrollsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1340;
   private static final int HOME_Z = -1288;
   private static final RelicLineScrollsScenario.Spell[] SPELLS = new RelicLineScrollsScenario.Spell[]{
      new RelicLineScrollsScenario.Spell("scroll_earthshaker_spires", 42, 14.0F), new RelicLineScrollsScenario.Spell("scroll_judgment_pillars", 46, 9.0F)
   };
   private Mob husk;
   private Vec3 huskBody = Vec3.ZERO;
   private final int[] aimStreak = new int[]{0};
   private long castStart = Long.MIN_VALUE;

   @Override
   public String description() {
      return "Earthshaker Spires and Pillars of Judgment: each cast once from the scroll key, the hit checked on the server, one shoulder frame each";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static float serverHealth(Minecraft mc, Mob m) {
      try {
         return HageQa.onServer(mc, p -> m.isAlive() ? m.getHealth() : 0.0F);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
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

      s.action("shoulder", GAME, 0.3F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });

      for (RelicLineScrollsScenario.Spell spell : SPELLS) {
         String tag = spell.id().substring("scroll_".length());
         s.action("arena_" + tag, GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(83, -81).getHeight(Types.MOTION_BLOCKING, 1340, -1288) + 1;

            for (int x = 1330; x <= 1350; x++) {
               for (int z = -1292; z <= -1270; z++) {
                  level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

                  for (int h = 0; h < 8; h++) {
                     level.setBlockAndUpdate(new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
                  }
               }
            }

            if (this.husk != null) {
               this.husk.discard();
            }

            p.teleportTo(level, 1340.5, y, -1287.5, Set.of(), 0.0F, 14.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            this.husk = spawnHusk(p, 1340.5, y, -1279.5);
            this.huskBody = new Vec3(1340.5, y + 0.9, -1279.5);
            RelicService.set(p, RelicState.EMPTY.grant(spell.id(), 1).equip(Slot.SCROLL, spell.id()));
            return null;
         }));
         s.waitFor(
            "client_has_" + tag,
            GAME,
            0.3F,
            10.0F,
            mc -> spell.id().equals(RelicClientState.equippedScroll()) && RelicClientState.scrollCount(spell.id()) == 1 && mc.player.onGround()
         );
         s.waitFor("aim_" + tag, GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.huskBody, this.aimStreak));
         s.action("press_" + tag, GAME, 0.3F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
         s.waitForTicks("started_" + tag, GAME, 0.0F, 20, 5.0F, mc -> {
            try {
               Long start = HageQa.onServer(mc, p -> {
                  CloverCastService.Running c = CloverCastService.casting(p);
                  return c != null && c.slot() == Slot.SCROLL ? c.startTick() : null;
               });
               if (start == null) {
                  return false;
               } else {
                  this.castStart = start;
                  return true;
               }
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         });
         s.waitForTicks("first_hit_" + tag, GAME, 0.0F, 80, 10.0F, mc -> mc.level.getGameTime() - this.castStart >= spell.firstHit() + 1);
         s.capture(tag + "_shoulder", GAME, 0.0F);
         s.waitForTicks("damage_" + tag, GAME, 0.0F, 60, 6.0F, mc -> serverHealth(mc, this.husk) <= 100.0F - spell.damage() + 0.5F);
         s.action(
            "log_" + tag,
            GAME,
            0.0F,
            (mc, a) -> a.log(
               String.format(
                  Locale.ROOT,
                  "%s: husk health %.1f of 100 (server) at cast age %d",
                  spell.id(),
                  serverHealth(mc, this.husk),
                  mc.level.getGameTime() - this.castStart
               )
            )
         );
         s.check("not_more_" + tag, GAME, 0.0F, mc -> serverHealth(mc, this.husk) >= 100.0F - (spell.id().endsWith("pillars") ? 3 : 1) * spell.damage() - 0.5F);
         s.waitForTicks("over_" + tag, GAME, 0.0F, 200, 15.0F, mc -> {
            try {
               return HageQa.onServer(mc, p -> CloverCastService.casting(p) == null);
            } catch (Exception var2x) {
               throw new IllegalStateException(var2x);
            }
         });
         s.action("cooldown_reset_" + tag, GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
            RelicService.set(p, RelicService.get(p).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
            return null;
         }));
      }

      s.action(
         "arena_earthshaker_spires_slope",
         GAME,
         0.5F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level().getServer().overworld();
               int y = level.getChunk(83, -81).getHeight(Types.MOTION_BLOCKING, 1340, -1288) + 1;

               for (int x = 1330; x <= 1350; x++) {
                  for (int z = -1292; z <= -1270; z++) {
                     int step = z >= -1279 ? 2 : (z >= -1283 ? 1 : 0);

                     for (int h = -1; h < step; h++) {
                        level.setBlockAndUpdate(
                           new BlockPos(x, y + h, z), h == step - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState()
                        );
                     }

                     for (int h = step; h < 10; h++) {
                        level.setBlockAndUpdate(new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
                     }
                  }
               }

               if (this.husk != null) {
                  this.husk.discard();
               }

               p.teleportTo(level, 1340.5, y, -1287.5, Set.of(), 0.0F, 10.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.resetFallDistance();
               this.husk = spawnHusk(p, 1340.5, y + 1, -1279.5);
               this.huskBody = new Vec3(1340.5, y + 1.9, -1279.5);
               RelicService.set(p, RelicState.EMPTY.grant("scroll_earthshaker_spires", 1).equip(Slot.SCROLL, "scroll_earthshaker_spires"));
               return null;
            }
         )
      );
      s.waitFor(
         "client_has_spires_slope",
         GAME,
         0.3F,
         10.0F,
         mc -> "scroll_earthshaker_spires".equals(RelicClientState.equippedScroll())
            && RelicClientState.scrollCount("scroll_earthshaker_spires") == 1
            && mc.player.onGround()
      );
      s.waitFor("aim_spires_slope", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.huskBody, this.aimStreak));
      s.action("press_spires_slope", GAME, 0.3F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.waitForTicks("started_spires_slope", GAME, 0.0F, 20, 5.0F, mc -> {
         try {
            Long start = HageQa.onServer(mc, p -> {
               CloverCastService.Running c = CloverCastService.casting(p);
               return c != null && c.slot() == Slot.SCROLL ? c.startTick() : null;
            });
            if (start == null) {
               return false;
            } else {
               this.castStart = start;
               return true;
            }
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.waitForTicks("full_wave_spires_slope", GAME, 0.0F, 80, 10.0F, mc -> mc.level.getGameTime() - this.castStart >= 50L);
      s.capture("earthshaker_spires_slope_shoulder", GAME, 0.0F);
      s.waitForTicks("damage_spires_slope", GAME, 0.0F, 60, 6.0F, mc -> serverHealth(mc, this.husk) <= 86.5F);
      s.action(
         "log_spires_slope",
         GAME,
         0.0F,
         (mc, a) -> a.log(
            String.format(
               Locale.ROOT,
               "scroll_earthshaker_spires (slope): husk health %.1f of 100 (server) at cast age %d",
               serverHealth(mc, this.husk),
               mc.level.getGameTime() - this.castStart
            )
         )
      );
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

   private record Spell(String id, int firstHit, float damage) {
   }
}
