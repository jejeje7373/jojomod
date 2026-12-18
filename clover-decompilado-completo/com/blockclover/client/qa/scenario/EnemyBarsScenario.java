package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.FighterBrain;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class EnemyBarsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AT = new Vec3(700.5, -60.0, 700.5);
   private final Map<String, Integer> ids = new HashMap<>();
   private ClientAudit.Script script;
   private float t = 2.0F;
   private String look = "boar";

   @Override
   public String description() {
      return "Enemy health bars: hit, heal, stun, armour, death, elite, spar, crowd, wall, ally, fade, HUD off, day and night";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   private void server(String name, float wait, EnemyBarsScenario.Server run) {
      this.t += wait;
      this.script.action(name, GAME, this.t, (mc, s) -> mc.getSingleplayerServer().execute(() -> {
         ServerPlayer player = (ServerPlayer)mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
         run.run(player.level(), player);
      }));
   }

   private void check(String name, float wait, Predicate<Minecraft> ok) {
      this.t += wait;
      this.script.action(name, GAME, this.t, (mc, s) -> HageQa.result(s, name, ok.test(mc), EnemyBars.shown().toString()));
   }

   private void waitUntil(String name, float wait, float maxSeconds, Predicate<Minecraft> ok) {
      this.t += wait;
      this.script.waitFor(name, GAME, this.t, maxSeconds, ok);
      this.t = 0.0F;
   }

   private void shot(String name, float wait) {
      this.t += wait;
      this.script.capture(name, GAME, this.t);
   }

   private EnemyBars.Shown bar(String who) {
      return EnemyBars.shown().stream().filter(b -> b.entity() == this.ids.getOrDefault(who, -1)).findFirst().orElse(null);
   }

   private boolean shows(String who) {
      return this.bar(who) != null && this.bar(who).cover() > 0.95;
   }

   private Mob mob(ServerLevel level, String who) {
      return (Mob)level.getEntity(this.ids.get(who));
   }

   private void spawn(ServerLevel level, ServerPlayer player, String who, String kit, int lv, double x, double z, boolean still) {
      Vec3 pos = AT.add(-x, 0.0, z);
      Mob mob;
      if (FighterLooks.look(kit) == null) {
         CloverBeast beast = CloverNpcs.spawnBeast(
            level, (EntityType<CloverBeast>)(FighterLooks.wolf(kit) ? CloverNpcs.WOLF : CloverNpcs.BOAR).get(), pos, 180.0F, true
         );
         mob = beast;
      } else {
         CloverPerson person = CloverNpcs.spawnPerson(level, "", pos, 180.0F, true);
         person.setLook(FighterLooks.look(kit));
         mob = person;
      }

      FighterKits.attach(mob, kit, lv, player.getUUID());
      if (still) {
         ((CloverFighter)mob).setBrain(new EnemyBarsScenario.Still());
      }

      this.ids.put(who, mob.getId());
   }

   private void hit(ServerLevel level, ServerPlayer player, String who, double share) {
      LivingEntity mob = this.mob(level, who);
      Combat.strike(player, mob, Strike.hand(mob.getMaxHealth() * share, 0, 0.0));
   }

   private void clear(float wait) {
      this.server("clear", wait, (level, player) -> {
         List<Entity> old = level.getEntities((Entity)null, player.getBoundingBox().inflate(60.0, 30.0, 60.0), e -> e instanceof Mob);
         old.forEach(Entity::discard);
         player.teleportTo(level, AT.x, AT.y, AT.z, Set.of(), 0.0F, 4.0F, true);
         player.setHealth(player.getMaxHealth());
      });
      this.t++;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;

      for (String command : List.of(
         "gamerule spawn_mobs false", "weather clear", "time set noon", "gamerule advance_time false", "difficulty normal", "fill 680 -60 680 730 -50 740 air"
      )) {
         s.command(command, GAME, 1.0F, command);
      }

      s.action(
         "camera",
         GAME,
         1.0F,
         (mc, x) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.getSingleplayerServer()
               .execute(() -> ((ServerPlayer)mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst()).setGameMode(GameType.SURVIVAL));
         }
      );
      this.clear(0.0F);
      this.one("day");
      s.command("night", GAME, this.t + 0.2F, "time set midnight");
      this.t += 0.5F;
      this.one("night");
      s.command("noon", GAME, this.t + 0.2F, "time set noon");
      this.t += 0.5F;
      this.clear(0.0F);
      this.server("spar", 0.2F, (level, player) -> this.spawn(level, player, "asta", "asta", 8, -0.8, 5.5, true));
      this.server("spar_ally", 0.0F, (level, player) -> this.spawn(level, player, "ally", "yuno_ally", 8, 2.4, 6.5, true));
      this.server("spar_hit", 1.5F, (level, player) -> {
         this.hit(level, player, "asta", 0.3);
         Combat.strike(player, this.mob(level, "ally"), Strike.hand(5.0, 0, 0.0));
      });
      this.shot("spar_day", 0.35F);
      this.check(
         "spar_bar", 0.3F, mc -> this.shows("asta") && this.bar("asta").spar() && this.bar("asta").tier() == 0 && this.bar("asta").name().equals("Asta")
      );
      this.check("ally_none", 0.0F, mc -> this.bar("ally") == null);
      this.server("spar_yield", 0.1F, (level, player) -> this.hit(level, player, "asta", 0.9));
      this.waitUntil("spar_yielding", 0.15F, 2.5F, mc -> this.bar("asta") != null && this.bar("asta").cover() < 0.9 && !this.bar("asta").dying());
      this.waitUntil("spar_gone", 0.2F, 2.5F, mc -> this.bar("asta") == null);
      this.clear(0.0F);
      this.server("crowd", 0.2F, (level, player) -> {
         double[][] at = new double[][]{{-1.2, 5.5}, {-0.2, 7.0}, {0.9, 8.5}, {0.4, 10.0}, {1.6, 6.5}, {-1.6, 11.0}, {2.2, 12.0}};

         for (int i = 0; i < at.length; i++) {
            this.spawn(level, player, "c" + i, i % 3 == 2 ? "boar" : "wolf", 3, at[i][0], at[i][1], true);
         }

         this.spawn(level, player, "leader", "bandit_leader", 8, 0.8, 13.5, true);
         this.spawn(level, player, "matriarch", "boar_matriarch", 7, -0.6, 16.0, true);
      });
      this.server(
         "crowd_hit",
         1.5F,
         (level, player) -> this.ids.keySet().stream().filter(k -> k.startsWith("c") || k.equals("leader") || k.equals("matriarch")).toList().forEach(k -> {
            if (this.mob(level, k) != null) {
               this.hit(level, player, k, 0.1 + 0.05 * Math.floorMod(k.hashCode(), 8));
            }
         })
      );
      this.shot("crowd_day", 1.2F);
      this.check("crowd_rule", 0.1F, mc -> {
         List<EnemyBars.Shown> all = EnemyBars.shown();
         return all.size() >= 3 && all.size() < 9 && all.stream().allMatch(b -> b.cover() > 0.95);
      });
      this.clear(0.0F);
      this.server("wolves", 0.2F, (level, player) -> {
         this.spawn(level, player, "w1", "wolf", 6, -1.6, 7.0, false);
         this.spawn(level, player, "w2", "wolf", 6, 1.6, 8.0, false);
      });
      this.t += 0.2F;
      s.waitFor("wolves_set_on_you", GAME, this.t, 8.0F, mc -> this.bar("w1") != null && this.bar("w2") != null);
      this.t = 0.3F;
      this.shot("wolves_day", 0.3F);
      this.server("wolf_hit", 0.2F, (level, player) -> this.hit(level, player, "w1", 0.3));
      this.shot("wolf_hit_day", 0.15F);
      this.clear(0.2F);
      this.check("pipeline_health_ok", 0.1F, mc -> {
         CloverPipelineHealth.Report report = CloverPipelineHealth.lastReport();
         return report != null && report.allHealthy() && report.checked() > 0;
      });
      this.server("sizes_spawn", 0.1F, (level, player) -> {
         this.spawn(level, player, "boar", "boar", 3, -1.2, 5.5, true);
         this.spawn(level, player, "matriarch", "boar_matriarch", 7, 2.0, 8.5, true);
      });
      this.server("sizes_hit", 1.2F, (level, player) -> {
         this.hit(level, player, "boar", 0.25);
         this.hit(level, player, "matriarch", 0.18);
      });
      this.t += 0.5F;
      s.action("resize_480", GAME, this.t, (mc, x) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480));
      this.waitUntil(
         "bars_at_480",
         0.3F,
         3.0F,
         mc -> mc.getWindow().getWidth() == 854
            && this.shows("boar")
            && this.shows("matriarch")
            && this.bar("boar").texel() >= 1
            && this.bar("boar").y() > 0
            && CloverHudLayers.drawn()[2] >= 1
      );
      this.shot("size_480", 0.05F);
      this.t += 0.1F;
      s.action("resize_720", GAME, this.t, (mc, x) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720));
      this.waitUntil(
         "bars_at_720", 0.3F, 3.0F, mc -> mc.getWindow().getWidth() == 1280 && this.shows("boar") && this.shows("matriarch") && this.bar("boar").texel() >= 1
      );
      this.t += 0.1F;
      s.action("resize_1440", GAME, this.t, (mc, x) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440));
      this.waitUntil(
         "bars_at_1440", 0.3F, 3.0F, mc -> mc.getWindow().getWidth() == 2560 && this.shows("boar") && this.shows("matriarch") && this.bar("boar").texel() >= 1
      );
      this.shot("size_1440", 0.05F);
      this.t += 0.1F;
      s.action("resize_1080_and_solid", GAME, this.t, (mc, x) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         System.setProperty("blockclover.bars.forceSolid", "true");
      });
      this.waitUntil(
         "bars_in_solid_fallback",
         0.3F,
         3.0F,
         mc -> mc.getWindow().getWidth() == 1920
            && CloverPipelineHealth.preferSolidBars()
            && this.shows("boar")
            && this.shows("matriarch")
            && this.bar("boar").x() < 860
      );
      this.shot("fallback_solid", 0.05F);
      this.t += 0.1F;
      s.action("restore_textured", GAME, this.t, (mc, x) -> System.clearProperty("blockclover.bars.forceSolid"));
      this.clear(0.2F);
      this.server("tidy", 0.5F, (level, player) -> player.setGameMode(GameType.CREATIVE));
      s.command("time", GAME, this.t + 0.1F, "gamerule advance_time true");
      s.done(GAME, this.t + 1.0F);
   }

   private void one(String light) {
      this.clear(0.0F);
      this.server(light + "_spawn", 0.2F, (level, player) -> {
         this.spawn(level, player, "boar", "boar", 3, -1.2, 5.5, true);
         this.spawn(level, player, "matriarch", "boar_matriarch", 7, 2.4, 9.0, true);
         this.spawn(level, player, "wolf", "wolf", 2, -6.0, 8.0, true);
         this.ids.put("beast", CloverNpcs.spawnBeast(level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), AT.add(10.0, 0.0, 7.0), 180.0F, true).getId());
         this.ids.put("pig", ((Pig)EntityTypes.PIG.spawn(level, BlockPos.containing(AT.add(-5.0, 0.0, 7.0)), EntitySpawnReason.COMMAND)).getId());
      });
      this.check(light + "_none_before", 1.5F, mc -> EnemyBars.shown().isEmpty());
      this.server(light + "_hit", 0.1F, (level, player) -> {
         this.hit(level, player, "boar", 0.2);
         this.hit(level, player, "matriarch", 0.12);
         this.hit(level, player, "wolf", 0.1);
         this.mob(level, "pig").hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
         Combat.strike(player, this.mob(level, "beast"), Strike.hand(2.0, 0, 0.0));
      });
      this.waitUntil(
         light + "_three_bars", 0.25F, 3.0F, mc -> this.shows("boar") && this.shows("matriarch") && this.shows("wolf") && EnemyBars.shown().size() == 3
      );
      this.shot(light + "_starts", 0.05F);
      this.check(
         light + "_boar",
         0.0F,
         mc -> this.bar("boar").level() == 3
            && this.bar("boar").tier() == 0
            && Math.abs(this.bar("boar").health() - 0.8) < 0.06
            && !this.bar("boar").name().isEmpty()
      );
      this.check(light + "_elite", 0.0F, mc -> this.bar("matriarch").tier() == 1 && this.bar("matriarch").phaseAt() == 0.5);
      this.server(light + "_hit2", 0.6F, (level, player) -> this.hit(level, player, "boar", 0.25));
      this.shot(light + "_flash", 0.1F);
      this.shot(light + "_chip", 0.25F);
      this.server(light + "_heal", 1.0F, (level, player) -> this.mob(level, "boar").heal(this.mob(level, "boar").getMaxHealth() * 0.25F));
      this.shot(light + "_heal", 0.25F);
      this.server(light + "_stun", 1.0F, (level, player) -> {
         HitStun.open(this.mob(level, "boar"), 60);
         HitStun.hyperArmour(this.mob(level, "matriarch"), level.getGameTime() + 60L);
      });
      this.check(light + "_states", 0.4F, mc -> this.bar("boar").stunned() && this.bar("matriarch").armoured());
      this.shot(light + "_stun", 0.0F);
      this.check(light + "_states_over", 3.2F, mc -> !this.bar("boar").stunned() && !this.bar("matriarch").armoured());
      this.server(
         light + "_again",
         0.1F,
         (level, player) -> this.ids
            .keySet()
            .stream()
            .filter(k -> Set.of("boar", "matriarch", "wolf").contains(k))
            .forEach(k -> this.hit(level, player, k, 0.05))
      );
      this.t++;
      this.script.command(light + "_wall", GAME, this.t, "fill 696 -60 703 708 -54 703 stone");
      this.check(light + "_wall_hides", 1.0F, mc -> EnemyBars.shown().isEmpty());
      this.shot(light + "_wall", 0.0F);
      this.script.command(light + "_wall_off", GAME, this.t, "fill 696 -60 703 708 -54 703 air");
      this.waitUntil(light + "_wall_gone", 0.2F, 3.0F, mc -> this.shows("boar"));
      this.t += 0.1F;
      this.script.action(light + "_f1", GAME, this.t, (mc, x) -> mc.gui.hud.toggle());
      this.check(light + "_hud_off", 0.3F, mc -> EnemyBars.shown().isEmpty());
      this.script.action(light + "_f1_back", GAME, this.t, (mc, x) -> mc.gui.hud.toggle());
      this.server(light + "_kill", 0.3F, (level, player) -> this.hit(level, player, "boar", 2.0));
      this.waitUntil(light + "_breaks", 0.1F, 2.0F, mc -> this.bar("boar") != null && this.bar("boar").dying());
      this.shot(light + "_death", 0.05F);
      this.server(light + "_last", 0.1F, (level, player) -> this.hit(level, player, "wolf", 0.1));
      this.waitUntil(light + "_boar_gone", 1.2F, 3.0F, mc -> this.bar("boar") == null);
      this.check(light + "_still_shown", 5.2F, mc -> this.shows("wolf"));
      this.waitUntil(light + "_fades", 1.5F, 3.0F, mc -> this.bar("wolf") == null);
   }

   private interface Server {
      void run(ServerLevel var1, ServerPlayer var2);
   }

   private static final class Still implements FighterBrain {
      @Override
      public void tick() {
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }
}
