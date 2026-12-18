package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.magic.UnlockMomentMotion;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class GrimoireAwardSoundScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private static final String RECEIVED = "blockclover:ui/grimoire_received_four_leaf";
   private static final String WRITTEN = "blockclover:ui/page_written";
   private static final String LUNGE = "asta_demon_slayer_flank_lunge";
   private static final String BUCKSHOT = "magna_exploding_buckshot";
   private final List<GrimoireAwardSoundScenario.Heard> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null) {
         Minecraft mc = Minecraft.getInstance();
         this.heard.add(new GrimoireAwardSoundScenario.Heard(s, mc.player == null ? -1 : mc.player.tickCount));
      }
   };
   private long start;
   private String current = "";
   private double master;
   private double uiBus;
   private CeremonyProgress story;
   private CeremonyProgress extra;
   private String savedQuests;
   private PlayerStats savedStats;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Grimoire award cues: one per tower reveal and per written page, deferred ones once when shown, none on reopen, sync or relog";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private static double burst() {
      GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
      return book == null ? -1.0 : GrimoireRevealPaint.plan(book, QuestHud.reducedMotion()).burst();
   }

   private long count(String id) {
      return this.heard.stream().filter(h -> h.id().equals(id)).count();
   }

   private List<GrimoireAwardSoundScenario.Heard> of(String id) {
      return this.heard.stream().filter(h -> h.id().equals(id)).toList();
   }

   private void stage(ClientAudit.Script s, String name) {
      s.action("stage_" + name, ANY, 0.0F, (mc, a) -> this.current = name);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      s.waitFor("no_moment_before_start", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action("save_and_listen", GAME, 0.2F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            this.story = CloverCeremony.progress(p);
            this.extra = CloverCeremony.extraAward(p);
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedStats = CloverStats.stats(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.savedSlots.add(p.getInventory().getItem(i).copy());
            }

            this.dimension = p.level().dimension();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            CloverStats.setLevel(p, 1);
            return null;
         });
         this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         this.uiBus = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.UI).get();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.02);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(1.0);
         this.start = Util.getMillis();
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
         a.log("buses master=" + mc.options.getFinalSoundSourceVolume(SoundSource.MASTER) + " ui=" + mc.options.getFinalSoundSourceVolume(SoundSource.UI));
      });
      this.stage(s, "tower");
      s.action(
         "to_the_tower",
         GAME,
         0.2F,
         (mc, a) -> HageQa.teleport(mc, CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, -90.0F, 0.0F, GameType.SURVIVAL)
      );
      s.waitFor("tower_loaded", GAME, 0.0F, 60.0F, HageQa.settled(CeremonySite.MARK.x, CeremonySite.MARK.z, 2));
      s.action("take_place", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("yuno")));
         p.teleportTo(HageQa.hage(p), CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, Set.of(), -90.0F, 0.0F, true);
         CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
         return null;
      }));
      s.waitFor("handed_over_in_the_film", GAME, 0.0F, 60.0F, mc -> GrimoireRevealScreen.due() && ClientCeremony.active());
      s.waitFor("reveal_opens_after_the_film", ANY, 0.0F, 30.0F, mc -> GrimoireRevealScreen.showing() && !ClientCeremony.active());
      s.action(
         "silent_while_deferred",
         REVEAL,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "no_received_cue_while_waiting_for_the_film",
            this.count("blockclover:ui/grimoire_received_four_leaf") == 0L,
            this.count("blockclover:ui/grimoire_received_four_leaf") + ""
         )
      );
      s.waitFor("received_cue", REVEAL, 0.0F, 8.0F, mc -> this.count("blockclover:ui/grimoire_received_four_leaf") == 1L);
      s.action(
         "received_at_burst",
         REVEAL,
         0.0F,
         (mc, a) -> {
            GrimoireAwardSoundScenario.Heard h = this.of("blockclover:ui/grimoire_received_four_leaf").getFirst();
            HageQa.result(
               a,
               "received_at_the_burst_on_ui",
               h.reveal >= h.burst && h.reveal < h.burst + 0.15 && h.sound.getSource() == SoundSource.UI,
               "t=" + h.reveal + " burst=" + h.burst + " source=" + h.sound.getSource().getName()
            );
         }
      );
      this.stage(s, "reveal_covered");
      s.action("cover_with_inventory", REVEAL, 0.5F, (mc, a) -> mc.gui.setScreen(new InventoryScreen(mc.player)));
      s.action("uncover", ANY, 1.0F, (mc, a) -> mc.gui.setScreen(null));
      s.waitFor("same_reveal_back", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
      s.waitFor("all_shown", REVEAL, 0.0F, 12.0F, mc -> GrimoireRevealScreen.allShown());
      s.action("close_reveal", REVEAL, 1.0F, (mc, a) -> ClientAudit.Script.press(mc, 257));
      s.waitFor("reveal_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRevealScreen.due());
      s.action(
         "one_received",
         GAME,
         0.5F,
         (mc, a) -> HageQa.result(
            a,
            "exactly_one_received_through_cover_and_close",
            this.count("blockclover:ui/grimoire_received_four_leaf") == 1L,
            this.count("blockclover:ui/grimoire_received_four_leaf") + ""
         )
      );
      this.stage(s, "page_now");
      s.action("stage_pages", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
            QuestQa.load(p, "{}");
         }

         HageQa.pastChurch(p, 4);
         HageQa.result(a, "story_on_for_pages", QuestService.state(p) != null, "");
         p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
         CloverStats.setLevel(p, 3);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         CloverPages.refresh(p);
         p.setGameMode(GameType.SURVIVAL);
         return p.teleportTo(p.level().getServer().overworld(), 16.5, -60.0, 16.5, Set.of(), 0.0F, 10.0F, true);
      }));
      s.waitFor(
         "pages_staged",
         GAME,
         0.5F,
         20.0F,
         mc -> mc.player.onGround()
            && !UnlockMoment.active()
            && UnlockMomentQueue.queue().isEmpty()
            && CloverPlayerGrimoire.equipped(mc.player) != null
            && "asta".equals(CloverPlayerGrimoire.equipped(mc.player).id())
      );
      s.action("earn_lunge", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> CloverStats.addXp(p, 1500L)));
      s.waitFor("moment_opens", GAME, 0.0F, 10.0F, mc -> UnlockMoment.active() && UnlockMoment.moves().equals(List.of("asta_demon_slayer_flank_lunge")));
      s.waitFor("written_cue", GAME, 0.0F, 8.0F, mc -> this.count("blockclover:ui/page_written") == 1L);
      s.action("written_at_pen", GAME, 0.0F, (mc, a) -> pen(a, this.of("blockclover:ui/page_written").getFirst(), "first"));
      s.waitFor("moment_closes", GAME, 0.0F, 20.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action(
         "one_written",
         GAME,
         0.5F,
         (mc, a) -> HageQa.result(
            a, "exactly_one_written_for_the_page", this.count("blockclover:ui/page_written") == 1L, this.count("blockclover:ui/page_written") + ""
         )
      );
      this.stage(s, "page_deferred");
      s.action("bind_magna_below_its_gate", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverStats.setLevel(p, 3);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         CloverPages.refresh(p);
         return null;
      }));
      s.waitFor(
         "magna_staged",
         GAME,
         0.5F,
         10.0F,
         mc -> !UnlockMoment.active()
            && UnlockMomentQueue.queue().isEmpty()
            && CloverPlayerGrimoire.equipped(mc.player) != null
            && "magna".equals(CloverPlayerGrimoire.equipped(mc.player).id())
      );
      s.action("open_sheet", GAME, 0.3F, (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      s.waitFor("sheet_open", CloverStatSheetScreen.class, 0.0F, 5.0F, mc -> true);
      s.action("earn_buckshot_behind_sheet", CloverStatSheetScreen.class, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> CloverStats.addXp(p, 1500L)));
      s.waitFor("page_waits", CloverStatSheetScreen.class, 0.0F, 5.0F, mc -> UnlockMomentQueue.queue().contains("magna_exploding_buckshot"));
      s.action(
         "silent_behind_sheet",
         CloverStatSheetScreen.class,
         3.0F,
         (mc, a) -> HageQa.result(
            a,
            "no_written_cue_while_the_sheet_is_open",
            this.count("blockclover:ui/page_written") == 1L && !UnlockMoment.active(),
            this.count("blockclover:ui/page_written") + " active=" + UnlockMoment.active()
         )
      );
      s.action("close_sheet", CloverStatSheetScreen.class, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      s.waitFor("deferred_moment_opens", GAME, 0.0F, 10.0F, mc -> UnlockMoment.active() && UnlockMoment.moves().equals(List.of("magna_exploding_buckshot")));
      s.waitFor("deferred_written_cue", GAME, 0.0F, 8.0F, mc -> this.count("blockclover:ui/page_written") == 2L);
      s.action("deferred_written_at_pen", GAME, 0.0F, (mc, a) -> pen(a, this.of("blockclover:ui/page_written").get(1), "deferred"));
      s.waitFor("deferred_moment_closes", GAME, 0.0F, 20.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      this.stage(s, "sync");
      s.action("refresh_attachments", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverPages.refresh(p);
         return null;
      }));
      s.action(
         "silent_after_sync",
         GAME,
         2.0F,
         (mc, a) -> HageQa.result(
            a,
            "no_award_cue_on_sync",
            this.count("blockclover:ui/grimoire_received_four_leaf") == 1L && this.count("blockclover:ui/page_written") == 2L,
            this.count("blockclover:ui/grimoire_received_four_leaf") + "/" + this.count("blockclover:ui/page_written")
         )
      );
      this.stage(s, "relog");
      s.action("disconnect", GAME, 0.0F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "rejoin", ANY, 0.2F, (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("rejoined", GAME, 0.0F, 100.0F, mc -> mc.player != null && mc.level != null);
      s.action(
         "silent_after_relog",
         GAME,
         5.0F,
         (mc, a) -> HageQa.result(
            a,
            "no_award_cue_on_relog",
            this.count("blockclover:ui/grimoire_received_four_leaf") == 1L
               && this.count("blockclover:ui/page_written") == 2L
               && !UnlockMoment.active()
               && !GrimoireRevealScreen.due(),
            this.count("blockclover:ui/grimoire_received_four_leaf") + "/" + this.count("blockclover:ui/page_written")
         )
      );
      s.action(
         "summary",
         GAME,
         0.2F,
         (mc, a) -> {
            NeoForge.EVENT_BUS.unregister(this.onSound);
            List<GrimoireAwardSoundScenario.Heard> awards = this.heard
               .stream()
               .filter(hx -> hx.id().equals("blockclover:ui/grimoire_received_four_leaf") || hx.id().equals("blockclover:ui/page_written"))
               .toList();
            HageQa.result(a, "award_cues_on_ui_bus", awards.stream().allMatch(hx -> hx.sound.getSource() == SoundSource.UI), awards.size() + " award cues");
            HageQa.result(
               a,
               "totals_one_reveal_two_pages",
               this.count("blockclover:ui/grimoire_received_four_leaf") == 1L && this.count("blockclover:ui/page_written") == 2L,
               this.count("blockclover:ui/grimoire_received_four_leaf") + "/" + this.count("blockclover:ui/page_written")
            );

            for (GrimoireAwardSoundScenario.Heard h : awards) {
               a.log("award " + new GsonBuilder().create().toJson(h.json()));
            }

            Path out = a.output().resolve("award_sounds.json");
            Files.writeString(
               out,
               new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("heard", this.heard.stream().map(GrimoireAwardSoundScenario.Heard::json).toList()))
            );
            a.log("wrote " + out + " (" + this.heard.size() + " sounds)");
         }
      );
      s.action("restore", GAME, 0.2F, (mc, a) -> {
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(this.uiBus);
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.story, this.extra);
            QuestQa.load(p, this.savedQuests);
            CloverStats.set(p, this.savedStats);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setChanged();
            CloverPages.refresh(p);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.5F);
   }

   private static void pen(ClientAudit.Script a, GrimoireAwardSoundScenario.Heard h, String name) {
      double write = UnlockMomentMotion.momentPlan(UnlockMomentMotion.data(), 1).pages().getFirst().write();
      HageQa.result(
         a,
         name + "_written_at_the_pen_on_ui",
         h.moment >= write && h.moment < write + 0.15 && h.sound.getSource() == SoundSource.UI,
         "t=" + h.moment + " write=" + write + " source=" + h.sound.getSource().getName()
      );
   }

   private final class Heard {
      final long ms;
      final int tick;
      final SoundInstance sound;
      final String stage;
      final double reveal;
      final double moment;
      final double burst;

      Heard(SoundInstance sound, int tick) {
         Objects.requireNonNull(GrimoireAwardSoundScenario.this);
         super();
         this.ms = Util.getMillis() - GrimoireAwardSoundScenario.this.start;
         this.stage = GrimoireAwardSoundScenario.this.current;
         this.reveal = GrimoireRevealScreen.seconds();
         this.moment = UnlockMoment.active() ? UnlockMoment.state()[0] : -1.0;
         this.burst = GrimoireAwardSoundScenario.burst();
         this.sound = sound;
         this.tick = tick;
      }

      String id() {
         return this.sound.getIdentifier().toString();
      }

      Map<String, Object> json() {
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("ms", this.ms);
         m.put("tick", this.tick);
         m.put("id", this.id());
         m.put("source", this.sound.getSource().getName());
         m.put("stage", this.stage);
         m.put("revealSeconds", this.reveal);
         m.put("revealBurst", this.burst);
         m.put("momentSeconds", this.moment);
         return m;
      }
   }
}
