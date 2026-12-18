package com.blockclover.client.qa.scenario;

import com.blockclover.client.bench.ClientPacingSampler;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.worldevent.WorldEventPerfBridge;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class ClientFpsFirstUseScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int BURST_FRAMES = 18;
   private static final List<ClientFpsFirstUseScenario.SpellCase> PLAYER_SPELLS = List.of(
      new ClientFpsFirstUseScenario.SpellCase("asta_sword_draw", "asta", "asta_anti_magic_sword"),
      new ClientFpsFirstUseScenario.SpellCase("yuno_wind_blades", "yuno", "yuno_wind_blades_shower"),
      new ClientFpsFirstUseScenario.SpellCase("yuno_crescent", "yuno", "yuno_crescent_kamaitachi"),
      new ClientFpsFirstUseScenario.SpellCase("yuno_tornado", "yuno", "yuno_towering_tornado"),
      new ClientFpsFirstUseScenario.SpellCase("yuno_spirit_dive", "yuno", "yuno_spirit_dive"),
      new ClientFpsFirstUseScenario.SpellCase("magna_fireball", "magna", "magna_exploding_fireball"),
      new ClientFpsFirstUseScenario.SpellCase("noelle_waterball", "noelle", "noelle_sea_dragons_waterball"),
      new ClientFpsFirstUseScenario.SpellCase("noelle_roar", "noelle", "noelle_sea_dragons_roar"),
      new ClientFpsFirstUseScenario.SpellCase("noelle_shield", "noelle", "noelle_water_shield"),
      new ClientFpsFirstUseScenario.SpellCase("mimosa_flowerbud", "mimosa", "mimosa_flowerbud_shot"),
      new ClientFpsFirstUseScenario.SpellCase("mimosa_flowerfield", "mimosa", "mimosa_princess_healing_flower_robe"),
      new ClientFpsFirstUseScenario.SpellCase("sekke_mana_blast", "sekke", "sekke_mana_blast"),
      new ClientFpsFirstUseScenario.SpellCase("sekke_cannonball", "sekke", "sekke_magnum_cannonball"),
      new ClientFpsFirstUseScenario.SpellCase("heath_ice_fang", "heath", "heath_heavenly_ice_fang"),
      new ClientFpsFirstUseScenario.SpellCase("lotus_smoke", "lotus", "lotus_smoke_cross"),
      new ClientFpsFirstUseScenario.SpellCase("mars_armor", "mars", "mars_mineral_armor"),
      new ClientFpsFirstUseScenario.SpellCase("luck_boots", "luck", "luck_lightning_boots"),
      new ClientFpsFirstUseScenario.SpellCase("revchi_chains", "revchi", "revchi_iron_chain_binding")
   );
   private static final List<String> BANDIT_SPELLS = List.of("bandit_stone_shot", "bandit_flame_rope", "bandit_frost_patch");
   private static final List<String> WITCH_SPELLS = List.of("witch_ash_volley", "witch_thread_snare", "witch_cinder_rake", "witch_curse_bloom");
   private ClientPacingSampler.EarlyEntryTrace entryTrace;
   private final List<ClientFpsFirstUseScenario.FirstUseEntry> entries = new ArrayList<>();
   private final List<Mob> spawned = new ArrayList<>();
   private ClientPacingSampler.BurstResult pendingFirst;
   private Mob stagedBandit;
   private CloverPerson stagedWitch;

   @Override
   public String description() {
      return "Cold world-entry and first-use vs second-use hitch measurements across all screens and spell families";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world_ready", ANY, 0.0F, 120.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen m) {
            m.onClose();
         }

         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.action(
         "capture_early_entry",
         ANY,
         1.0F,
         (mc, log) -> {
            mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.entryTrace = ClientPacingSampler.earlyEntryTrace();
            log.log(
               String.format(
                  Locale.ROOT,
                  "early_entry: frames=%d firstWorldFrame=%.2fms (cpu=%.2fms) maxFrame=%.2fms (cpu=%.2fms at idx=%d) top5=%s",
                  this.entryTrace.totalFrames(),
                  this.entryTrace.firstWorldFrameMs(),
                  this.entryTrace.firstWorldRenderCpuMs(),
                  this.entryTrace.maxFrameMs(),
                  this.entryTrace.maxRenderCpuMs(),
                  this.entryTrace.maxFrameIndex(),
                  this.entryTrace.top5Ms()
               )
            );
            HageQa.onServer(mc, p -> {
               HageQa.pastTower(p);
               p.setGameMode(GameType.SURVIVAL);
               p.teleportTo(HageQa.hage(p), 24.5, 74.0, -10.5, Set.of(), 0.0F, 5.0F, true);
               return null;
            });
         }
      );
      s.command("day", ANY, 0.05F, "execute in blockclover:hage run time set 6000");
      s.command("still_time", ANY, 0.05F, "gamerule advance_time false");
      s.waitFor("hage_settled", ANY, 0.1F, 60.0F, HageQa.settled(24.5, -10.5, 6));
      this.probePair(s, "screen_e_status", "screen", mc -> mc.gui.setScreen(new CloverStatSheetScreen()), mc -> mc.gui.setScreen(null));
      this.probePair(s, "screen_e_equipment", "screen", mc -> {
         CloverStatSheetScreen sheet = new CloverStatSheetScreen();
         sheet.setTab("equipment");
         mc.gui.setScreen(sheet);
      }, mc -> mc.gui.setScreen(null));
      this.probePair(s, "screen_e_grimoire", "screen", mc -> {
         CloverStatSheetScreen sheet = new CloverStatSheetScreen();
         sheet.setTab("grimoire");
         mc.gui.setScreen(sheet);
      }, mc -> mc.gui.setScreen(null));
      this.probePair(s, "screen_skill_tree", "screen", mc -> SkillTreeScreen.openFromSheet(), mc -> mc.gui.setScreen(null));
      this.probePair(s, "screen_customize", "screen", mc -> CustomizeScreen.openEdit(), mc -> mc.gui.setScreen(null));
      this.probePair(s, "screen_quest_journal", "screen", mc -> mc.gui.setScreen(new QuestJournalScreen()), mc -> mc.gui.setScreen(null));
      s.action("enter_battle_mode", ANY, 0.0F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });

      for (ClientFpsFirstUseScenario.SpellCase sc : PLAYER_SPELLS) {
         this.probePair(s, "spell_" + sc.id(), "player_spell", mc -> HageQa.onServer(mc, p -> {
            CloverGrimoires.Book book = CloverGrimoires.book(sc.bookId());
            if (book != null) {
               CloverPlayerGrimoire.bind(p, book);
               CloverCastService.tryCastSkillMove(p, book, sc.moveId());
            }

            return null;
         }), mc -> {});
      }

      s.action("stage_npc_casters", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         this.stagedBandit = FighterKits.spawn(hage, "bandit", new Vec3(24.5, 74.0, -3.5), 180.0F);
         if (this.stagedBandit != null) {
            FighterKits.attach(this.stagedBandit, "bandit", 5, p.getUUID(), "", null, false);
            this.stagedBandit.setNoAi(true);
            this.spawned.add(this.stagedBandit);
         }

         if (FighterKits.spawn(hage, "witch_raider", new Vec3(24.5, 79.0, -1.5), 180.0F) instanceof CloverPerson cp) {
            FighterKits.attach(cp, "witch_raider", 8, null, "fps_fu_witch", null, false);
            cp.setNoAi(true);
            cp.setNoGravity(true);
            cp.setWitchFlight(0, hage.getGameTime());
            cp.setWitchMounted(true);
            this.stagedWitch = cp;
            this.spawned.add(cp);
         }

         return null;
      }));

      for (String move : BANDIT_SPELLS) {
         this.probePair(s, "spell_" + move, "bandit_spell", mc -> HageQa.onServer(mc, p -> {
            if (this.stagedBandit != null && !this.stagedBandit.isRemoved()) {
               CloverCastService.tryCastNpc(this.stagedBandit, move, () -> p.position().add(0.0, 0.8, 0.0));
            }

            return null;
         }), mc -> {});
      }

      for (String move : WITCH_SPELLS) {
         this.probePair(s, "spell_" + move, "witch_spell", mc -> HageQa.onServer(mc, p -> {
            if (this.stagedWitch != null && !this.stagedWitch.isRemoved()) {
               WorldEventPerfBridge.witchCast(this.stagedWitch, move, p.position());
            }

            return null;
         }), mc -> {});
      }

      s.action("write_first_use_report", ANY, 0.1F, this::writeReport);
      s.done(ANY, 0.2F);
   }

   private void probePair(ClientAudit.Script s, String id, String category, ClientFpsFirstUseScenario.Trigger trigger, ClientFpsFirstUseScenario.Trigger reset) {
      s.action("first_" + id, ANY, 0.0F, (mc, log) -> {
         ClientPacingSampler.startBurst(id + "_1st", 18);
         trigger.run(mc);
      });
      s.waitFor("wait_first_" + id, ANY, 0.0F, 10.0F, mc -> ClientPacingSampler.burstDone());
      s.action("reset_first_" + id, ANY, 0.0F, (mc, log) -> {
         this.pendingFirst = ClientPacingSampler.lastBurst();
         reset.run(mc);
      });
      long[] gapStart = new long[]{-1L};
      s.waitFor("gap_" + id, ANY, 0.0F, 5.0F, mc -> {
         if (gapStart[0] < 0L) {
            gapStart[0] = System.nanoTime();
         }

         return System.nanoTime() - gapStart[0] >= 300000000L;
      });
      s.action("second_" + id, ANY, 0.0F, (mc, log) -> {
         ClientPacingSampler.startBurst(id + "_2nd", 18);
         trigger.run(mc);
      });
      s.waitFor("wait_second_" + id, ANY, 0.0F, 10.0F, mc -> ClientPacingSampler.burstDone());
      s.action(
         "record_" + id,
         ANY,
         0.0F,
         (mc, log) -> {
            ClientPacingSampler.BurstResult first = this.pendingFirst;
            ClientPacingSampler.BurstResult second = ClientPacingSampler.lastBurst();
            reset.run(mc);
            if (first != null && second != null) {
               ClientFpsFirstUseScenario.FirstUseEntry e = new ClientFpsFirstUseScenario.FirstUseEntry(
                  id,
                  category,
                  first.maxFrameMs(),
                  first.maxRenderCpuMs(),
                  second.maxFrameMs(),
                  second.maxRenderCpuMs(),
                  first.maxFrameMs() - second.maxFrameMs(),
                  first.uiUploads(),
                  second.uiUploads(),
                  first.gcPauses(),
                  first.gcMaxMs()
               );
               this.entries.add(e);
               log.log(
                  String.format(
                     Locale.ROOT,
                     "first_use %-28s 1st=%.2fms (cpu=%.2fms) 2nd=%.2fms (cpu=%.2fms) delta=%+.2fms uiUp=%d/%d gc=%d/%dms",
                     id,
                     e.firstMaxFrameMs(),
                     e.firstMaxCpuMs(),
                     e.secondMaxFrameMs(),
                     e.secondMaxCpuMs(),
                     e.deltaMaxFrameMs(),
                     e.firstUiUploads(),
                     e.secondUiUploads(),
                     e.firstGcPauses(),
                     e.firstGcMaxMs()
                  )
               );
            }
         }
      );
   }

   private void writeReport(Minecraft mc, ClientAudit.Script log) throws IOException {
      Map<String, Object> root = new LinkedHashMap<>();
      root.put("earlyEntry", this.entryTrace);
      root.put("entries", this.entries);
      Path out = log.output().resolve("fps-first-use.json");
      Files.createDirectories(out.getParent());
      Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(root));
      log.log("wrote " + out);
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientPacingSampler.stopQuietly();
      if (mc.gui.screen() != null) {
         mc.gui.setScreen(null);
      }

      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(() -> {
            for (Mob m : this.spawned) {
               if (!m.isRemoved()) {
                  m.discard();
               }
            }

            this.spawned.clear();
         });
      }
   }

   private record FirstUseEntry(
      String id,
      String category,
      double firstMaxFrameMs,
      double firstMaxCpuMs,
      double secondMaxFrameMs,
      double secondMaxCpuMs,
      double deltaMaxFrameMs,
      int firstUiUploads,
      int secondUiUploads,
      int firstGcPauses,
      long firstGcMaxMs
   ) {
   }

   private record SpellCase(String id, String bookId, String moveId) {
   }

   @FunctionalInterface
   private interface Trigger {
      void run(Minecraft var1) throws Exception;
   }
}
