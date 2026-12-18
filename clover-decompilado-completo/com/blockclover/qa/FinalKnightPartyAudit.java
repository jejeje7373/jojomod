package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.Strike;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Spars;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class FinalKnightPartyAudit {
   private static final String QUEST = "prelude/sep_final_trial";
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final List<String> ROLES = List.of("A", "B", "C");
   private static final Map<String, Object> evidence = new LinkedHashMap<>();
   private static int step;
   private static long start;
   private static Mob knight;
   private static boolean done;

   private FinalKnightPartyAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> {
         start = System.nanoTime();

         try {
            Files.writeString(DIR.resolve("ready"), "ready");
         } catch (IOException var2) {
            throw new UncheckedIOException(var2);
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, event -> {
         if (!done && event.getServer().getTickCount() % 2 == 0) {
            try {
               if (System.nanoTime() - start > 780000000000L) {
                  throw new IllegalStateException("Timeout at stage " + step);
               }

               tick(event.getServer());
            } catch (Exception var2) {
               evidence.put("failure", var2.toString());
               finish(event.getServer());
            }
         }
      });
   }

   private static void tick(MinecraftServer server) throws IOException {
      List<ServerPlayer> players = ROLES.stream().map(r -> server.getPlayerList().getPlayerByName("FightQa" + r)).toList();
      if (step == 8) {
         if (players.stream().allMatch(p -> p == null)) {
            finish(server);
         }
      } else if (!players.contains(null)) {
         ServerPlayer a = players.get(0);
         ServerPlayer b = players.get(1);
         ServerPlayer outsider = players.get(2);
         switch (step) {
            case 0:
               Files.write(DIR.resolve("members"), players.stream().map(p -> p.getUUID().toString()).toList());
               break;
            case 1:
               if (!Parties.together(a, b)) {
                  return;
               }

               check("entered_world_after_character_creation", players.stream().noneMatch(CloverRaceRoll::held));

               for (ServerPlayer p : players) {
                  p.setGameMode(GameType.SURVIVAL);
                  CloverStats.setLevel(p, 8);
                  p.setHealth(p.getMaxHealth());
               }

               PersonalFightServerAudit.stage(List.of(a, b), "prelude/sep_final_trial", 2, "skull");

               for (ServerPlayer member : List.of(a, b)) {
                  String book = member == a ? "asta" : "yuno";
                  member.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book(book)));
               }

               CloverModeService.keyToggle(a);
               QuestQa.goTo(outsider, "skull");
               PersonalFightServerAudit.place(outsider, a.position(), 2);
               break;
            case 2:
               knight = Spars.rival(a);
               if (knight == null) {
                  knight = Spars.rival(b);
               }

               if (knight == null || !FightGroups.participants(knight).containsAll(List.of(a, b))) {
                  return;
               }

               check(
                  "two_admitted_one_outsider",
                  FightGroups.roster(knight).equals(Set.of(a.getUUID(), b.getUUID())) && !FightGroups.canInteract(outsider, knight)
               );
               GroupScaling.Scale scale = GroupScaling.forNpc(knight);
               if (scale.health() < 1.979) {
                  return;
               }

               check("duo_curve", Math.abs(scale.health() - 1.98) < 0.001 && Math.abs(scale.damage() - 1.26) < 0.001 && Math.abs(scale.pace() - 1.035) < 0.001);
               evidence.put("scale", List.of(scale.health(), scale.damage(), scale.pace()));
               evidence.put("fighter", knight.getUUID().toString());
               evidence.put("displayMaxHp", knight.getMaxHealth());
               evidence.put("players", List.of(CloverStats.stats(a).level(), CloverStats.stats(b).level()));

               for (ServerPlayer viewer : players) {
                  viewer.lookAt(Anchor.EYES, knight.getEyePosition());
               }

               check("outsider_strike_rejected", !Combat.strike(outsider, knight, Strike.hand(20.0, 1, 0.0)));
               check("participant_lands_attack", Combat.strike(b, knight, Strike.hand(6.0, 1, 0.0)));
               knight.setHealth(knight.getMaxHealth() * 0.64F);
               break;
            case 3:
               CloverCastService.Running cast = CloverCastService.casting(knight);
               if (cast == null || !cast.moveId().equals("knight_heaven_splitting_flash")) {
                  return;
               }

               evidence.put("phase2", cast.moveId());
               knight.setHealth(knight.getMaxHealth() * 0.31F);
               break;
            case 4:
               CloverCastService.Running cast = CloverCastService.casting(knight);
               if (cast == null || !cast.moveId().equals("knight_awakening")) {
                  return;
               }

               evidence.put("phase3", cast.moveId());

               for (ServerPlayer viewer : players) {
                  viewer.lookAt(Anchor.EYES, knight.getEyePosition());
               }

               Files.write(DIR.resolve("trial"), List.of(knight.getId() + "", a.getId() + "", outsider.getId() + ""));
               break;
            case 5:
               if (!ROLES.stream().allMatch(r -> Files.exists(DIR.resolve("trial" + r + ".ack")))) {
                  return;
               }

               FighterPhase phase = FighterPhase.of(knight);
               check("arena_active", phase != null && phase.arena() != null && phase.arena().swords() == 12);
               knight.setHealth(2.0F);
               break;
            case 6:
               if (!Combat.strike(b, knight, Strike.hand(12.0, 1, 0.0))) {
                  return;
               }

               if (!Combat.claimOf(knight).over()) {
                  return;
               }

               evidence.put("finisher", b.getPlainTextName());
               break;
            case 7:
               QuestData.Step hostStep = QuestService.currentStep(a, "prelude/sep_final_trial");
               QuestData.Step guestStep = QuestService.currentStep(b, "prelude/sep_final_trial");
               if (hostStep == null || guestStep == null || !"verdict".equals(hostStep.id) || !"verdict".equals(guestStep.id)) {
                  return;
               }

               evidence.put("partyQuestSteps", List.of(hostStep.id, guestStep.id));
               check("outsider_has_no_trial_credit", QuestService.currentStep(outsider, "prelude/sep_final_trial") == null);
               Files.writeString(DIR.resolve("done"), "Both participants earned verdict");
               break;
            default:
               throw new IllegalStateException("Unknown stage " + step);
         }

         step++;
         BlockClover.LOGGER.info("Final Knight party QA reached stage {}", step);
      }
   }

   private static void check(String name, boolean ok) {
      evidence.put(name, ok);
      if (!ok) {
         throw new IllegalStateException(name);
      }
   }

   private static void finish(MinecraftServer server) {
      done = true;

      try {
         evidence.put("status", step == 8 && !evidence.containsKey("failure") ? "passed" : "failed");
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(evidence));
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      } finally {
         server.halt(false);
      }
   }
}
