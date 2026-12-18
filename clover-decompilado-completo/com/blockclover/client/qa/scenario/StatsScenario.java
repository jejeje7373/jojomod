package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.network.TrainStatPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatsTable;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class StatsScenario implements ClientQaScenario {
   private static final String TAG = "clover_qa_enemy";
   private static final int ENEMY_LEVEL = 11;
   private static final float IDLE_KILL_AT = 34.0F;

   @Override
   public String description() {
      return "Stats: synced stats and health, level and Stage gate, Training Points payload, kill XP, idle rule, mana, death";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static StatsTable table() {
      return CloverStats.table();
   }

   private static PlayerStats stats(Minecraft mc) {
      return CloverStats.stats(mc.player);
   }

   private static long totalXp(PlayerStats stats) {
      return LevelRules.xpTotal(table(), stats.level()) + stats.xp();
   }

   private static boolean healthMatchesStats(Player player) {
      return Math.abs(player.getMaxHealth() - CloverStats.derived(player).health()) < 0.001;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.1F, "weather clear");
      script.check("stats_rolled_and_synced", game, 1.5F, mc -> stats(mc).rolled());
      script.check("health_from_stats", game, 1.5F, mc -> healthMatchesStats(mc.player));
      script.action("log_start", game, 1.6F, (mc, s) -> s.log("start: " + stats(mc) + ", max health " + mc.player.getMaxHealth()));
      script.command("set_race", game, 2.0F, "clover stats race @a human commoner");
      script.command("set_grimoire", game, 2.0F, "clover stats grimoire @a none");
      script.command("set_level", game, 2.0F, "clover stats level @a 9");
      script.command("reset_points", game, 2.0F, "clover stats resetpoints @a");
      script.command("close_gate", game, 2.0F, "clover stats gate @a 10 false");
      script.check(
         "level_9",
         game,
         2.8F,
         mc -> stats(mc).level() == 9 && stats(mc).xp() == 0L && stats(mc).race().equals("human") && stats(mc).trained().equals(StatPoints.ZERO)
      );
      script.check("level_9_health", game, 2.8F, mc -> healthMatchesStats(mc.player));
      long pastGate = LevelRules.xpToNext(table(), 9) + LevelRules.xpToNext(table(), 10) + 500L;
      script.command("xp_past_gate", game, 3.0F, "clover stats xp @a " + pastGate);
      script.check("held_at_gate_10", game, 3.8F, mc -> stats(mc).level() == 10 && stats(mc).xp() == LevelRules.xpToNext(table(), 10));
      script.command("clear_gate", game, 4.0F, "clover stats gate @a 10 true");
      script.check("level_11_after_gate", game, 4.8F, mc -> stats(mc).level() == 11 && stats(mc).xp() == 0L);
      script.action("train_payloads", game, 5.0F, (mc, s) -> {
         ClientPacketDistributor.sendToServer(new TrainStatPayload("body", 3), new CustomPacketPayload[0]);
         ClientPacketDistributor.sendToServer(new TrainStatPayload("strength", 5), new CustomPacketPayload[0]);
         ClientPacketDistributor.sendToServer(new TrainStatPayload("power", 1000), new CustomPacketPayload[0]);
      });
      script.check("trained_body_3_only", game, 6.0F, mc -> stats(mc).trained().equals(new StatPoints(3, 0, 0)));
      script.check("trained_health", game, 6.0F, mc -> healthMatchesStats(mc.player) && CloverStats.derived(mc.player).total().body() == 3);
      String summon = "execute as @p at @s run summon minecraft:husk ^ ^ ^4 {NoAI:1b,PersistenceRequired:1b,Silent:1b,Tags:[\"clover_qa_enemy\"]}";
      String tag = "clover enemy @e[type=minecraft:husk,tag=clover_qa_enemy] 11 standard";
      script.command("summon_idle_enemy", game, 7.0F, summon);
      script.command("tag_idle_enemy", game, 7.5F, tag);
      script.command("mana_zero", game, 8.0F, "clover stats mana @a 0");
      script.check("exhausted", game, 8.8F, mc -> !CloverMana.canCast(mc.player) && CloverMana.current(mc.player) < 1.5 && slowed(mc.player));
      float lockout = (float)table().exhaustion().lockoutSeconds();
      script.check("exhaustion_over", game, 8.0F + lockout + 1.5F, mc -> CloverMana.canCast(mc.player) && !slowed(mc.player));
      script.check("mana_regenerates", game, 8.0F + lockout + 3.0F, mc -> CloverMana.current(mc.player) > 0.0);
      script.action(
         "log_mana",
         game,
         8.0F + lockout + 3.1F,
         (mc, s) -> s.log(String.format(Locale.ROOT, "mana %.2f / %.2f", CloverMana.current(mc.player), CloverMana.max(mc.player)))
      );
      script.action("kill_idle_enemy", game, 34.0F, (mc, s) -> killEnemy(mc, s, false));
      script.command("summon_enemy", game, 35.0F, summon);
      script.command("tag_enemy", game, 35.5F, tag);
      script.action("look_around", game, 36.0F, (mc, s) -> mc.player.setYRot(mc.player.getYRot() + 15.0F));
      script.action("kill_enemy", game, 37.0F, (mc, s) -> killEnemy(mc, s, true));
      script.check("client_sees_kill_xp", game, 38.0F, mc -> stats(mc).level() == 11 && stats(mc).xp() > 0L);
      script.command("kill_player", game, 39.0F, "kill @a");
      script.action("respawn", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.check(
         "stats_kept_on_death",
         game,
         2.0F,
         mc -> stats(mc).level() == 11 && stats(mc).trained().equals(new StatPoints(3, 0, 0)) && stats(mc).race().equals("human")
      );
      script.check("respawn_full_health", game, 2.0F, mc -> healthMatchesStats(mc.player) && Math.abs(mc.player.getHealth() - mc.player.getMaxHealth()) < 0.001);
      script.check(
         "respawn_full_mana", game, 2.0F, mc -> Math.abs(CloverMana.current(mc.player) - CloverMana.max(mc.player)) < 1.0E-6 && CloverMana.canCast(mc.player)
      );
      script.action("log_end", game, 2.1F, (mc, s) -> s.log("end: " + stats(mc) + ", health " + mc.player.getHealth() + " / " + mc.player.getMaxHealth()));
      script.capture("respawned", game, 3.0F);
      script.done(game, 3.5F);
   }

   private static boolean slowed(Player player) {
      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      return speed != null && speed.getModifier(CloverMana.EXHAUSTION_SLOW) != null;
   }

   private static void killEnemy(Minecraft mc, ClientAudit.Script s, boolean expectXp) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      server.execute(
         () -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
               s.fail("kill: no server player");
            } else {
               ServerLevel level = player.level();
               List<Husk> enemies = level.getEntitiesOfClass(
                  Husk.class, player.getBoundingBox().inflate(16.0), husk -> husk.isAlive() && husk.entityTags().contains("clover_qa_enemy")
               );
               if (enemies.size() != 1) {
                  s.fail("kill: expected one tagged enemy, found " + enemies.size());
                  enemies.forEach(Entity::discard);
               } else {
                  Husk enemy = enemies.get(0);
                  PlayerStats before = CloverStats.stats(player);
                  long expected = expectXp ? Math.round(LevelRules.killXp(table(), before.level(), 11, "standard") * CloverServerConfig.xpRate()) : 0L;
                  enemy.hurtServer(level, player.damageSources().playerAttack(player), 1000.0F);
                  long gained = totalXp(CloverStats.stats(player)) - totalXp(before);
                  s.log("kill " + (expectXp ? "active" : "idle") + ": enemy dead " + !enemy.isAlive() + ", XP +" + gained + " (expected +" + expected + ")");
                  if (enemy.isAlive()) {
                     s.fail("kill: the enemy survived");
                     enemy.discard();
                  }

                  if (gained != expected) {
                     s.fail("kill_xp_" + (expectXp ? "active" : "idle") + ": gained " + gained + ", expected " + expected);
                  }
               }
            }
         }
      );
   }
}
