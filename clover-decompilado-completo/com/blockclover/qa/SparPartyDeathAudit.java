package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class SparPartyDeathAudit {
   private static final String AUG = "prelude/aug_spar";
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final float PRE_HEALTH = 14.0F;
   private static final int DIAMOND_SLOT = 5;
   private static final int XP_LEVEL = 5;
   private static final Map<String, Object> evidence = new LinkedHashMap<>();
   private static int step;
   private static int since;
   private static long start;
   private static boolean done;
   private static Mob rival;
   private static String victimName;
   private static String survivorName;
   private static final Map<String, float[]> PRE = new LinkedHashMap<>();

   private SparPartyDeathAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         start = System.nanoTime();
         write("ready", "ready");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.LOWEST,
            LivingDeathEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  Component var5 = p.getCombatTracker().getDeathMessage();
                  evidence.put("death_of", p.getPlainTextName());
                  evidence.put("death_cancelled", String.valueOf(e.isCanceled()));
                  evidence.put("death_message", var5.getString());
                  evidence.put("death_key", var5.getContents() instanceof TranslatableContents t ? t.getKey() : "");
                  evidence.put(
                     "death_args",
                     var5.getContents() instanceof TranslatableContents tx
                        ? Arrays.stream(tx.getArgs()).map(arg -> arg instanceof Component c ? c.getString() : String.valueOf(arg)).toList()
                        : List.of()
                  );
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!done && e.getServer().getTickCount() % 2 == 0) {
            try {
               if (System.nanoTime() - start > 600000000000L) {
                  throw new IllegalStateException("Timeout at stage " + step);
               }

               tick(e.getServer());
            } catch (RuntimeException var2) {
               var2.printStackTrace();
               evidence.put("failure", var2.toString());
               finish(e.getServer());
            }
         }
      });
   }

   private static void tick(MinecraftServer server) {
      List<ServerPlayer> players = List.of("A", "B").stream().map(r -> server.getPlayerList().getPlayerByName("FightQa" + r)).toList();
      if (step == 6) {
         if (players.stream().allMatch(px -> px == null)) {
            finish(server);
         }
      } else if (!players.contains(null)) {
         ServerPlayer a = players.get(0);
         ServerPlayer b = players.get(1);
         int now = server.getTickCount();
         if (step > 1 && now - since > 2400) {
            throw new IllegalStateException("Stage " + step + " took over 2 minutes");
         } else {
            switch (step) {
               case 0:
                  for (ServerPlayer p : players) {
                     CloverStats.setRace(p, "human", "commoner");
                  }

                  write("members", String.join("\n", players.stream().map(px -> px.getUUID().toString()).toList()));
                  break;
               case 1:
                  if (!Parties.together(a, b)) {
                     return;
                  }

                  for (ServerLevel level : server.getAllLevels()) {
                     level.getGameRules().set(GameRules.KEEP_INVENTORY, false, server);
                  }

                  for (ServerPlayer p : players) {
                     p.setGameMode(GameType.SURVIVAL);
                     CloverStats.setLevel(p, 8);
                     if (!QuestQa.reset(p)) {
                        throw new IllegalStateException("Cannot reset quest save");
                     }

                     QuestQa.month(p, "august");
                     if (!QuestQa.start(p, "prelude/aug_spar") || !QuestQa.step(p, "prelude/aug_spar")) {
                        throw new IllegalStateException("Cannot stage prelude/aug_spar");
                     }

                     p.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 7));
                     p.setExperienceLevels(5);
                     p.getFoodData().setFoodLevel(17);
                     p.getFoodData().setSaturation(0.0F);
                     p.setHealth(14.0F);
                     CloverMana.set(p, CloverMana.max(p) * 0.5);
                  }

                  evidence.put("staged_steps", List.of(stepId(a), stepId(b)));
                  QuestQa.goTo(a, "square");
                  PersonalFightServerAudit.place(a, a.position(), 0);
                  QuestQa.goTo(b, "square");
                  PersonalFightServerAudit.place(b, a.position(), 1);
                  break;
               case 2:
                  rival = Spars.rival(a) != null ? Spars.rival(a) : Spars.rival(b);
                  if (rival == null) {
                     for (ServerPlayer p : players) {
                        PRE.put(p.getPlainTextName(), new float[]{p.getHealth(), (float)CloverMana.current(p)});
                     }

                     return;
                  }

                  if (!FightGroups.participants(rival).containsAll(List.of(a, b))) {
                     return;
                  }

                  UUID owner = Combat.claimOf(rival).owner();
                  ServerPlayer host = b.getUUID().equals(owner) ? b : a;
                  ServerPlayer victim = host == a ? b : a;
                  victimName = victim.getPlainTextName();
                  survivorName = host.getPlainTextName();
                  evidence.put("rival", rival.getName().getString());
                  evidence.put("host", host.getPlainTextName());
                  evidence.put("victim", victimName);
                  evidence.put("participants", FightGroups.participants(rival).stream().map(Player::getPlainTextName).toList());
                  evidence.put("survivor_in_bout_health", host.getHealth());
                  write("victim", victimName.substring(victimName.length() - 1));
                  victim.hurtServer(victim.level(), victim.damageSources().mobAttack(rival), 1000.0F);
                  check("victim_died", victim.isDeadOrDying());
                  check("rival_yielded", Combat.claimOf(rival).over());
                  check("rival_alive", rival.isAlive() && !rival.isRemoved());
                  check("survivor_alive", host.isAlive());
                  evidence.put("survivor_health_after", host.getHealth());
                  evidence.put("survivor_mana_after", CloverMana.current(host));
                  float[] pre = PRE.get(survivorName);
                  evidence.put("survivor_pre_spar", pre == null ? "unseen" : List.of(pre[0], pre[1]));
                  check("survivor_health_restored", pre != null && Math.abs(host.getHealth() - pre[0]) <= 0.005F * host.getMaxHealth());
                  check("survivor_mana_restored", pre != null && Math.abs(CloverMana.current(host) - pre[1]) <= 0.02 * CloverMana.max(host));
                  List<?> args = (List<?>)evidence.get("death_args");
                  check(
                     "death_message_ok",
                     "false".equals(evidence.get("death_cancelled"))
                        && victimName.equals(evidence.get("death_of"))
                        && String.valueOf(evidence.get("death_key")).startsWith("death.attack.blockclover.spar")
                        && args != null
                        && args.size() == 2
                        && String.valueOf(args.get(0)).endsWith(victimName)
                        && "Asta".equals(args.get(1))
                  );
                  break;
               case 3:
                  ServerPlayer victim = byName(players, victimName);
                  ServerPlayer survivor = byName(players, survivorName);
                  if (!victim.isAlive() || victim.isDeadOrDying()) {
                     return;
                  }

                  evidence.put(
                     "victim_after_respawn", List.of(stepId(victim), count(victim), victim.experienceLevel, victim.getInventory().getItem(5).toString())
                  );
                  evidence.put("survivor_after", List.of(stepId(survivor), count(survivor)));
                  check("victim_back_to_s1", "s1".equals(stepId(victim)) && count(victim) == 0);
                  check("survivor_back_to_s1", "s1".equals(stepId(survivor)) && count(survivor) == 0);
                  check("victim_kept_items", victim.getInventory().getItem(5).is(Items.DIAMOND) && victim.getInventory().getItem(5).getCount() == 7);
                  check("victim_kept_xp", victim.experienceLevel == 5);
                  write("respawned", "ok");
                  break;
               case 4:
                  if (!Files.exists(DIR.resolve("sparA.ack")) || !Files.exists(DIR.resolve("sparB.ack"))) {
                     return;
                  }

                  for (ServerPlayer p : players) {
                     if (!QuestQa.step(p, "prelude/aug_spar")) {
                        throw new IllegalStateException("Cannot finish s1 for " + p.getPlainTextName());
                     }
                  }

                  evidence.put("after_retalk", List.of(stepId(a), count(a), stepId(b), count(b)));
                  check("retalk_reaches_s2", "s2".equals(stepId(a)) && "s2".equals(stepId(b)));
                  QuestQa.goTo(a, "square");
                  PersonalFightServerAudit.place(a, a.position(), 0);
                  QuestQa.goTo(b, "square");
                  PersonalFightServerAudit.place(b, a.position(), 1);
                  break;
               case 5:
                  Mob fresh = Spars.rival(a) != null ? Spars.rival(a) : Spars.rival(b);
                  if (fresh == null || Combat.claimOf(fresh).over() || !FightGroups.participants(fresh).containsAll(List.of(a, b))) {
                     return;
                  }

                  evidence.put(
                     "fresh_bout",
                     List.of(
                        fresh.getName().getString(),
                        fresh == rival ? "same rival" : "new rival",
                        FightGroups.participants(fresh).stream().map(Player::getPlainTextName).toList()
                     )
                  );
                  check("fresh_bout_both_participants", true);
                  write("done", "ok");
                  break;
               default:
                  throw new IllegalStateException("Unknown stage " + step);
            }

            step++;
            since = now;
            BlockClover.LOGGER.info("Spar party death QA reached stage {}", step);
         }
      }
   }

   private static ServerPlayer byName(List<ServerPlayer> players, String name) {
      return players.stream().filter(p -> p.getPlainTextName().equals(name)).findFirst().orElseThrow();
   }

   private static String stepId(ServerPlayer p) {
      QuestData.Step current = QuestService.currentStep(p, "prelude/aug_spar");
      return current == null ? "none" : current.id;
   }

   private static int count(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      QuestState.Progress progress = state == null ? null : state.quests.get("prelude/aug_spar");
      return progress == null ? -1 : progress.count;
   }

   private static void check(String name, boolean ok) {
      evidence.put(name, ok);
   }

   private static void write(String name, String content) {
      try {
         Path temporary = DIR.resolve(name + ".tmp");
         Files.writeString(temporary, content);
         Files.move(temporary, DIR.resolve(name), StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      done = true;

      try {
         evidence.put("status", step == 6 && !evidence.containsKey("failure") && !evidence.containsValue(Boolean.FALSE) ? "passed" : "failed");
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(evidence));
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      } finally {
         server.halt(false);
      }
   }
}
