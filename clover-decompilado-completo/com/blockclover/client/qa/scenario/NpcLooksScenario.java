package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.CreatureData;
import com.blockclover.npc.NpcLooks;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class NpcLooksScenario implements ClientQaScenario {
   private static final int ROW = 6;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private double floor;
   private int savedFov;
   private int failuresBefore;
   private double before;
   private Difficulty savedDifficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Spawn and draw every person look; boar and wolf: idle, walk, run and each action; invulnerability and transient spawns";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("stage", GAME, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");
      script.command("creative", GAME, 0.5F, "gamemode creative @a");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("clear_sky", GAME, 0.6F, "weather clear");
      script.command("no_slimes", GAME, 0.7F, "kill @e[type=minecraft:slime]");
      script.command("ground", GAME, 1.0F, "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 8");
      script.action("view", GAME, 2.0F, (mc, s) -> {
         this.floor = mc.player.getY();
         this.savedFov = (Integer)mc.options.fov().get();
         this.failuresBefore = CharacterRenderer.stats().failures();
         mc.options.fov().set(50);
         hideHud(mc, true);
         server(mc, s, level -> {
            this.savedDifficulty = level.getServer().getWorldData().getDifficulty();
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
            clear(level);
         });
      });
      List<String> ids = new ArrayList<>(NpcLooks.npcIds());
      AppearanceCatalog.get().portraits().keySet().stream().sorted().filter(id -> !ids.contains(id)).forEach(ids::add);
      float t = 2.2F;

      for (int from = 0; from < ids.size(); from += 6) {
         List<String> row = ids.subList(from, Math.min(ids.size(), from + 6));
         String name = "row" + from / 6;

         for (int i = 0; i < row.size(); i++) {
            double x = 16.5 + (row.size() - 1) * 0.75 - i * 1.5;
            script.command(
               "spawn_" + row.get(i),
               GAME,
               t + 0.1F,
               "execute in minecraft:overworld positioned "
                  + x
                  + " -60 22.5 positioned over motion_blocking_no_leaves rotated 180 0 run clover npc spawn "
                  + row.get(i)
            );
         }

         script.waitFor(name + "_drawn", GAME, t + 0.4F, 25.0F, mc -> {
            List<CloverPerson> people = people(mc);
            return people.size() == row.size() && people.stream().allMatch(NpcLooksScenario::drawn);
         });
         script.check(name + "_ids", GAME, 0.1F, mc -> people(mc).stream().allMatch(person -> row.contains(person.npcId())));
         script.capture(name + "_front", GAME, 0.8F);
         script.action(
            name + "_walk",
            GAME,
            1.0F,
            (mc, s) -> server(
               mc,
               s,
               level -> all(level, CloverPerson.class)
                  .forEach(person -> person.getNavigation().moveTo(person.getX(), person.getY(), person.getZ() + 12.0, 1.0))
            )
         );
         script.capture(name + "_walk", GAME, 2.6F);
         script.action(name + "_clear", GAME, 3.0F, (mc, s) -> server(mc, s, NpcLooksScenario::clear));
         t = 3.4F;
      }

      script.action("blow", GAME, t, (mc, s) -> server(mc, s, level -> {
         CloverPerson person = CloverNpcs.spawnPerson(level, "lily", new Vec3(16.5, this.floor, 22.5), 180.0F, true);
         person.hurtServer(level, level.damageSources().magic(), 5.0F);
         if (person.getHealth() != person.getMaxHealth()) {
            s.fail("a story person was hurt");
         }

         if (person.shouldBeSaved() || person.isPushable() || person.shouldShowName()) {
            s.fail("a transient story person is saved, pushable or named");
         }
      }));
      script.action("clear_people", GAME, t + 0.3F, (mc, s) -> server(mc, s, NpcLooksScenario::clear));
      this.beast(script, t + 0.6F, "boar", List.of("charge", "hit"));
      this.beast(script, 0.6F, "wolf", List.of("bite", "bite_shake"));
      script.check("no_render_failures", GAME, 0.7F, mc -> CharacterRenderer.stats().failures() == this.failuresBefore);
      script.action("restore", GAME, 0.8F, (mc, s) -> {
         server(mc, s, level -> level.getServer().setDifficulty(this.savedDifficulty, true));
         mc.options.fov().set(this.savedFov);
         hideHud(mc, false);
      });
      script.done(GAME, 1.2F);
   }

   private void beast(ClientAudit.Script script, float t, String id, List<String> actions) {
      script.action(id + "_spawn", GAME, t, (mc, s) -> server(mc, s, level -> {
         CloverBeast beast = CloverNpcs.spawnBeast(level, type(id), new Vec3(16.5, this.floor, 22.5), 90.0F, true);
         beast.goalSelector.removeAllGoals(goal -> true);
         CloverNpcs.spawnPerson(level, "hage_field_blue", new Vec3(19.2, this.floor, 22.5), 180.0F, true);
      }));
      script.waitFor(id + "_seen", GAME, t + 0.2F, 15.0F, mc -> beasts(mc).size() == 1 && people(mc).size() == 1 && drawn(people(mc).getFirst()));
      script.capture(id + "_idle_side", GAME, 0.8F);
      script.action(id + "_turn", GAME, 1.0F, (mc, s) -> server(mc, s, level -> face(level, 180.0F)));
      script.capture(id + "_idle_front", GAME, 2.0F);
      script.action(id + "_turn_threequarter", GAME, 2.2F, (mc, s) -> server(mc, s, level -> face(level, 135.0F)));
      script.capture(id + "_idle_threequarter", GAME, 3.0F);
      float at = 3.4F;

      for (String gait : List.of("walk", "run")) {
         script.action(id + "_" + gait, GAME, at, (mc, s) -> server(mc, s, level -> {
            for (CloverBeast beast : all(level, CloverBeast.class)) {
               beast.snapTo(20.5, this.floor, 22.5, 90.0F, 0.0F);
               beast.getNavigation().moveTo(8.5, this.floor, 22.5, gait.equals("walk") ? 0.5 : 1.15);
            }
         }));
         script.capture(id + "_" + gait, GAME, at + 1.4F);
         script.action(
            id + "_" + gait + "_speed",
            GAME,
            at + 1.5F,
            (mc, s) -> beasts(mc)
               .forEach(
                  beast -> {
                     double speed = Math.hypot(beast.getX() - beast.xo, beast.getZ() - beast.zo) * 20.0;
                     s.log(
                        id
                           + " "
                           + gait
                           + ": "
                           + speed
                           + " blocks/s, clip "
                           + beast.data().gait(speed)
                           + " at rate "
                           + beast.data().rate(beast.data().gait(speed), speed)
                     );
                  }
               )
         );
         at += 4.0F;
      }

      for (String clip : actions) {
         script.action(id + "_" + clip, GAME, at, (mc, s) -> server(mc, s, level -> {
            for (CloverBeast beast : all(level, CloverBeast.class)) {
               beast.getNavigation().stop();
               beast.snapTo(18.5, this.floor, 22.5, 90.0F, 0.0F);
               face(level, 90.0F);
               this.before = beast.getX();
               beast.playAction(clip);
            }
         }));
         float seconds = (float)CreatureData.get(id).length().get(clip).doubleValue();

         for (int i = 1; i <= 4; i++) {
            script.capture(id + "_" + clip + "_" + i, GAME, at + seconds * (0.15F + 0.2F * i));
         }

         script.action(id + "_" + clip + "_end", GAME, at + seconds + 0.5F, (mc, s) -> server(mc, s, level -> {
            for (CloverBeast beast : all(level, CloverBeast.class)) {
               double want = beast.data().travelled(clip, 0, beast.data().ticks(clip));
               double got = this.before - beast.getX();
               s.log(id + " " + clip + " travelled " + got + " of " + want);
               if (!beast.action().isEmpty() || Math.abs(got - want) > 0.3) {
                  s.fail(id + " " + clip + " ended with action '" + beast.action() + "' after " + got + " of " + want + " blocks");
               }
            }
         }));
         at += seconds + 1.0F;
      }

      script.action(id + "_clear", GAME, at, (mc, s) -> server(mc, s, NpcLooksScenario::clear));
      script.waitFor(id + "_gone", GAME, at + 0.3F, 5.0F, mc -> beasts(mc).isEmpty());
   }

   private static boolean drawn(CloverPerson person) {
      return CharacterRenderer.drawnTier(person.getId()) >= 0;
   }

   private static EntityType<CloverBeast> type(String id) {
      return id.equals("boar") ? (EntityType)CloverNpcs.BOAR.get() : (EntityType)CloverNpcs.WOLF.get();
   }

   private static void face(ServerLevel level, float yaw) {
      for (CloverBeast beast : all(level, CloverBeast.class)) {
         beast.setYRot(yaw);
         beast.setYBodyRot(yaw);
         beast.setYHeadRot(yaw);
      }
   }

   private static void clear(ServerLevel level) {
      all(level, CloverPerson.class).forEach(Entity::discard);
      all(level, CloverBeast.class).forEach(Entity::discard);
   }

   private static <T extends Mob> List<T> all(ServerLevel level, Class<T> type) {
      return level.getEntitiesOfClass(type, new AABB(-60.0, -80.0, -60.0, 90.0, 320.0, 90.0));
   }

   private static List<CloverPerson> people(Minecraft mc) {
      return mc.level.getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(40.0));
   }

   private static List<CloverBeast> beasts(Minecraft mc) {
      return mc.level.getEntitiesOfClass(CloverBeast.class, mc.player.getBoundingBox().inflate(40.0));
   }

   private static void server(Minecraft mc, ClientAudit.Script s, Consumer<ServerLevel> work) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      server.submit(() -> {
         ServerPlayer player = server.getPlayerList().getPlayer(id);

         try {
            work.accept(player.level());
         } catch (RuntimeException var6) {
            s.fail("server step threw " + var6);
         }
      }).join();
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
