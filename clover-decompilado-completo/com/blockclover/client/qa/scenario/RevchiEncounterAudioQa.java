package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.site.Encounters;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;

final class RevchiEncounterAudioQa {
   private final List<RevchiEncounterAudioQa.Voice> voices = new CopyOnWriteArrayList<>();
   private final Consumer<PlaySoundSourceEvent> sound = event -> {
      SoundInstance source = event.getSound();
      ClientLevel level = Minecraft.getInstance().level;
      Identifier id = source.getIdentifier();
      if (level != null && id.getNamespace().equals("blockclover") && id.getPath().startsWith("revchi/")) {
         this.voices
            .add(
               new RevchiEncounterAudioQa.Voice(
                  id.getPath(), level.getGameTime(), source.getX(), source.getY(), source.getZ(), source.isRelative(), source.getSource().name()
               )
            );
      }
   };
   private final Map<SoundSource, Double> buses = new EnumMap<>(SoundSource.class);
   private String oldSave;
   private ServerLevel home;
   private Vec3 at;
   private int npc;

   void story(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.action("M7_lane_quest_entry", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.sound);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.NEUTRAL)) {
            OptionInstance<Double> option = mc.options.getSoundSourceOptionInstance(bus);
            this.buses.put(bus, (Double)option.get());
            option.set(1.0);
         }

         HageQa.onServer(mc, p -> {
            this.home = p.level();
            this.at = p.position();
            this.oldSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            if (!QuestQa.reset(p)) {
               QuestQa.load(p, "{}");
               QuestQa.reset(p);
            }

            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 5);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 4);
            CloverGrimoires.Book book = CloverGrimoires.book("hage_three_leaf");
            CloverPlayerGrimoire.bind(p, book);
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
            p.setHealth(p.getMaxHealth());
            QuestQa.start(p, "prelude/m7");
            QuestQa.step(p, "prelude/m7");
            QuestQa.goTo(p, "lane");
            return null;
         });
      });
      s.waitFor("owned_boss_and_real_chain_audio", any, 0.0F, 85.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);

         try {
            return HageQa.onServer(mc, p -> {
               Optional<Mob> boss = Encounters.foes(p).stream().filter(e -> "chain_bandit".equals(Combat.kitOf(e))).findFirst();
               if (boss.isEmpty()) {
                  return false;
               } else {
                  this.npc = boss.get().getId();
                  return this.voices.stream().anyMatch(v -> v.id().contains("shackle_clamp") || v.id().contains("viper_graze"));
               }
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.action("record_owned_M7_channels", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("M7_CHAIN_CHANNELS boss=" + this.npc + " owner=" + p.getUUID() + " " + new Gson().toJson(this.voices));
         QuestQa.reset(p);
         QuestQa.load(p, this.oldSave);
         p.teleportTo(this.home, this.at.x, this.at.y, this.at.z, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
   }

   void begin() {
      this.voices.clear();
   }

   void finish(ClientAudit.Script audit, String move, String fixture, long start, List<Map<String, Object>> hits) {
      CloverRevchiScore.Score score = CloverRevchiScore.BANK.scores().get(move);
      String prefix = move.equals("revchi_iron_chain_binding") ? "revchi/rev_u_bind_" : "revchi/rev_u_viper_";
      List<RevchiEncounterAudioQa.Voice> current = this.voices.stream().filter(v -> v.id().startsWith(prefix) && v.tick() >= start).toList();
      List<RevchiEncounterAudioQa.Voice> contact = current.stream()
         .filter(v -> score.cues().stream().anyMatch(c -> c.contactBeat() != null && c.sound().equals(v.id())))
         .toList();
      List<Map<String, Object>> direct = hits.stream().filter(h -> move.equals(h.get("move")) && ((Number)h.get("damage")).doubleValue() > 0.0).toList();
      boolean miss = fixture.equals("interrupt") || fixture.equals("dodge");
      boolean finalHit = contact.stream().anyMatch(v -> v.id().endsWith("converge_hit"));
      boolean finalPierce = contact.stream().anyMatch(v -> v.id().endsWith("converge_pierce"));
      List<Integer> impactAges = direct.stream().map(h -> ((Number)h.get("age")).intValue()).toList();
      boolean finalExpected = move.equals("revchi_pitless_viper") && impactAges.stream().anyMatch(age -> age >= CloverRevchiKit.page(move).finalAt() - 1);
      boolean gates = miss
         ? direct.isEmpty() && contact.isEmpty()
         : !direct.isEmpty() && !contact.isEmpty() && finalHit == finalExpected && finalPierce == finalExpected;
      if (fixture.equals("interrupt")) {
         gates &= current.stream().noneMatch(v -> v.tick() - start >= 22L);
      }

      if (fixture.equals("late_interrupt")) {
         gates &= !finalHit && !finalPierce;
      }

      TreeMap<String, Integer> expected = new TreeMap<>();
      TreeMap<String, Integer> actual = new TreeMap<>();

      for (CloverRevchiScore.Cue cue : score.cues()) {
         if (cue.contactBeat() != null && !miss) {
            boolean heard = fixture.equals("endpoint") || move.equals("revchi_iron_chain_binding");
            if (fixture.equals("late_interrupt")) {
               heard = cue.contactBeat() < CloverRevchiKit.viper().finalAt();
            }

            if (move.equals("revchi_pitless_viper") && fixture.equals("between_ticks")) {
               heard = cue.contactBeat().equals(CloverRevchiKit.viper().rakes().getFirst());
            }

            if (heard) {
               expected.merge(cue.sound(), 1, Integer::sum);
            }
         }
      }

      for (RevchiEncounterAudioQa.Voice voice : contact) {
         actual.merge(voice.id(), 1, Integer::sum);
      }

      gates &= expected.equals(actual);
      boolean matched = contact.stream().allMatch(v -> impactAges.stream().anyMatch(age -> Math.abs(v.tick() - start - age.intValue()) <= 12L));
      HageQa.result(
         audit,
         move + "_" + fixture + "_decoded_sound",
         gates && matched && !current.isEmpty() && current.stream().noneMatch(v -> v.relative || !v.bus.equals("NEUTRAL")),
         "damage ages=" + impactAges + " decoded=" + current.size() + " contacts=" + actual + " expected=" + expected
      );
      audit.log(
         "REVCHI_SOUND "
            + new Gson().toJson(Map.of("move", move, "case", fixture, "start", start, "damage", new ArrayList<Map<String, Object>>(hits), "voices", current))
      );
   }

   void close(Minecraft mc) {
      NeoForge.EVENT_BUS.unregister(this.sound);
      this.buses.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
   }

   private record Voice(String id, long tick, double x, double y, double z, boolean relative, String bus) {
   }
}
