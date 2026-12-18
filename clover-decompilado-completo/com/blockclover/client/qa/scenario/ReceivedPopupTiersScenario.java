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
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.GrimoireRevealPayload;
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
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ReceivedPopupTiersScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private static final String K = "blockclover.screen.grimoire_received.";
   private static final String CUES = "blockclover:ui/grimoire_received";
   private static final String[] BEATS = new String[]{"fall", "ignite", "extra", "burst", "open", "name", "done"};
   private static final List<ReceivedPopupTiersScenario.Tier> TIERS = List.of(
      new ReceivedPopupTiersScenario.Tier("magna", 3, "blockclover:ui/grimoire_received", 0.05, 0),
      new ReceivedPopupTiersScenario.Tier("yuno", 4, "blockclover:ui/grimoire_received_four_leaf", 0.015, 12910550),
      new ReceivedPopupTiersScenario.Tier("asta", 5, "blockclover:ui/grimoire_received_five_leaf", 0.005, 16758954)
   );
   private final List<ReceivedPopupTiersScenario.Heard> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null && s.getIdentifier().toString().startsWith("blockclover:ui/grimoire_received")) {
         GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
         GrimoireRevealPaint.Plan plan = book == null ? null : GrimoireRevealPaint.plan(book, QuestHud.reducedMotion());
         this.heard
            .add(
               new ReceivedPopupTiersScenario.Heard(
                  Util.getMillis() - this.start,
                  s.getIdentifier().toString(),
                  s.getSource().getName(),
                  this.current,
                  GrimoireRevealScreen.seconds(),
                  plan == null ? -1.0 : plan.burst(),
                  plan == null ? -1.0 : plan.done()
               )
            );
      }
   };
   private long start;
   private String current = "";
   private double master;
   private double uiBus;
   private int guiScale;
   private int width;
   private int height;
   private double chance;
   private Difficulty difficulty = Difficulty.NORMAL;
   private CeremonyProgress story;
   private CeremonyProgress extra;
   private PlayerStats savedStats;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;

   @Override
   public String description() {
      return "Grimoire received, three tiers through the real ceremony: frame, ribbon, odds, the build-up to its end, skip, one tier cue each";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   private long count(String id) {
      return this.heard.stream().filter(h -> h.id.equals(id)).count();
   }

   private static String say(String key) {
      return I18n.get("blockclover.screen.grimoire_received." + key, new Object[0]);
   }

   private static void viewport(ClientAudit.Script s, String label, int w, int h, int scale) {
      s.action(label + "_viewport", ANY, 0.2F, (mc, a) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(scale);
      });
      s.waitFor(label + "_viewport_ready", ANY, 0.0F, 10.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private static void noMoment(ClientAudit.Script s, String name) {
      s.waitFor(name, GAME, 0.3F, 60.0F, mc -> {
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
   }

   private static void beat(ClientAudit.Script s, ReceivedPopupTiersScenario.Tier tier, String size, String beat) {
      s.waitFor(tier.id + "_" + size + "_hold_" + beat, REVEAL, 0.0F, 5.0F, mc -> {
         GrimoireRevealPaint.Plan plan = GrimoireRevealPaint.plan(GrimoireRevealScreen.shown(), false);
         double burst = plan.burst();

         GrimoireRevealScreen.qaHold(switch (beat) {
            case "fall" -> 1.0;
            case "ignite" -> burst - 0.75;
            case "extra" -> burst - 0.2;
            case "burst" -> burst + 0.08;
            case "open" -> burst + 0.45;
            case "name" -> burst + 1.2;
            default -> plan.done() + 1.0;
         });
         return true;
      });
      s.capture(tier.id + "_" + size + "_" + beat, REVEAL, 0.5F);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.5F, 30.0F, mc -> mc.player != null && mc.player.isAlive());
      s.action("difficulty_seen", GAME, 0.2F, (mc, a) -> this.difficulty = mc.getSingleplayerServer().getWorldData().getDifficulty());
      s.command("peaceful", GAME, 0.2F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.3F, "kill @e[type=!minecraft:player]");
      s.action("to_ground", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.dimension = p.level().dimension();
         this.home = p.position();
         this.mode = p.gameMode();
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      noMoment(s, "no_moment_before_start");
      s.action("save_and_listen", GAME, 0.2F, (mc, a) -> {
         String conf = System.getenv("ALSOFT_CONF");
         boolean wave = conf != null && Files.isRegularFile(Path.of(conf)) && Files.readString(Path.of(conf)).replace(" ", "").contains("drivers=wave");
         HageQa.result(a, "audio_is_capture_only", wave, "ALSOFT_CONF=" + conf);
         HageQa.onServer(mc, p -> {
            this.story = CloverCeremony.progress(p);
            this.extra = CloverCeremony.extraAward(p);
            this.savedStats = CloverStats.stats(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.savedSlots.add(p.getInventory().getItem(i).copy());
            }

            CloverStats.setLevel(p, 1);
            return null;
         });
         this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         this.uiBus = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.UI).get();
         this.guiScale = (Integer)mc.options.guiScale().get();
         this.width = mc.getWindow().getWidth();
         this.height = mc.getWindow().getHeight();
         if (wave) {
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0);
            mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(1.0);
         }

         this.start = Util.getMillis();
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
      });
      viewport(s, "hd", 1920, 1080, 3);

      for (int k = 0; k < TIERS.size(); k++) {
         ReceivedPopupTiersScenario.Tier tier = TIERS.get(k);
         String id = tier.id;
         boolean rare = tier.leaves > 3;
         s.action(id + "_stage", GAME, 0.2F, (mc, a) -> {
            this.current = id + "_ceremony";
            HageQa.teleport(mc, CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, -90.0F, 0.0F, GameType.SURVIVAL);
         });
         s.waitFor(id + "_tower_loaded", GAME, 0.0F, 60.0F, HageQa.settled(CeremonySite.MARK.x, CeremonySite.MARK.z, 2));
         s.action(id + "_take_place", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry(id)));
            p.teleportTo(HageQa.hage(p), CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, Set.of(), -90.0F, 0.0F, true);
            CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
            return null;
         }));
         s.waitFor(id + "_handed_over_in_the_film", GAME, 0.0F, 90.0F, mc -> GrimoireRevealScreen.due() && ClientCeremony.active());
         s.waitFor(id + "_reveal_opens_after_the_film", ANY, 0.0F, 60.0F, mc -> GrimoireRevealScreen.showing() && !ClientCeremony.active());
         long before = k;
         s.action(
            id + "_silent_while_deferred",
            REVEAL,
            0.0F,
            (mc, a) -> {
               GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
               this.chance = book.chance();
               HageQa.result(a, id + "_book_and_leaves", book.id().equals(id) && book.leaves() == tier.leaves, book.id() + " " + book.leaves());
               HageQa.result(
                  a,
                  id + "_no_cue_before_the_burst",
                  this.count(tier.cue) == 0L && this.heard.size() == before * 2L,
                  this.count(tier.cue) + " of " + this.heard.size()
               );
            }
         );
         s.waitFor(id + "_cue", REVEAL, 0.0F, 10.0F, mc -> this.count(tier.cue) == 1L);
         s.action(
            id + "_cue_at_burst",
            REVEAL,
            0.0F,
            (mc, a) -> {
               ReceivedPopupTiersScenario.Heard h = this.heard.getLast();
               HageQa.result(
                  a,
                  id + "_tier_cue_at_the_burst_on_ui",
                  h.id.equals(tier.cue) && h.reveal >= h.burst && h.reveal < h.burst + 0.15 && h.source.equals(SoundSource.UI.getName()),
                  h.id + " t=" + h.reveal + " burst=" + h.burst + " source=" + h.source
               );
            }
         );
         s.waitFor(id + "_all_shown", REVEAL, 0.0F, 12.0F, mc -> GrimoireRevealScreen.allShown());
         s.action(
            id + "_reached_its_end",
            REVEAL,
            0.0F,
            (mc, a) -> {
               GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
               GrimoireRevealPaint.Plan plan = GrimoireRevealPaint.plan(book, QuestHud.reducedMotion());
               double t = GrimoireRevealScreen.seconds();
               HageQa.result(
                  a,
                  id + "_build_up_ran_to_its_end",
                  t >= plan.done() && t < plan.done() + 0.5 && GrimoireRevealScreen.showing(),
                  "t=" + t + " done=" + plan.done() + " burst=" + plan.burst()
               );
            }
         );
         s.action(
            id + "_tier_paint",
            REVEAL,
            0.5F,
            (mc, a) -> {
               GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
               int[] grid = GrimoireRevealScreen.grid();
               GrimoireRevealPaint.Layout L = GrimoireRevealPaint.layout(grid[0], grid[1], book);
               int[] f = L.frame();
               int corner = GrimoireRevealScreen.uiTexel(f[0] + 2, f[1] + 2);
               int band = GrimoireRevealScreen.uiTexel(f[0] + 100, f[1]);
               int rule = GrimoireRevealScreen.uiTexel(L.cx(), L.ribbon() + 1);
               String rank = I18n.get("blockclover.screen.grimoire.rarity." + book.rarity(), new Object[0]);
               int tone = GrimoireBagData.tones(book.rarity()).l();
               HageQa.result(
                  a,
                  id + "_rarity_ribbon",
                  rule == (0xFF000000 | tone) && rank.equals(tier.leaves == 5 ? "Mythical" : (tier.leaves == 4 ? "Legendary" : "Epic")),
                  Integer.toHexString(rule) + " " + rank
               );
               HageQa.result(
                  a,
                  id + "_tier_chance",
                  Math.abs(book.chance() - tier.probability) < 1.0E-12 && say("chance").equals("TIER CHANCE"),
                  rank + " " + GrimoireRevealPaint.chanceText(book.chance())
               );
               if (!rare) {
                  HageQa.result(a, id + "_no_frame", corner == 0 && band == 0, Integer.toHexString(corner) + " " + Integer.toHexString(band));
               } else {
                  HageQa.result(
                     a, id + "_frame", corner == (0xFF000000 | tier.jewel) && band != 0, Integer.toHexString(corner) + " " + Integer.toHexString(band)
                  );
                  HageQa.result(
                     a,
                     id + "_cover",
                     say("rarity." + tier.leaves).equals(tier.leaves == 5 ? "FIVE-LEAF GRIMOIRE" : "FOUR-LEAF GRIMOIRE"),
                     say("rarity." + tier.leaves)
                  );
               }
            }
         );

         for (String beat : BEATS) {
            beat(s, tier, "1920x1080", beat);
         }

         viewport(s, id + "_small", 854, 480, 2);
         beat(s, tier, "854x480", "extra");
         beat(s, tier, "854x480", "done");
         s.action(
            id + "_small_still_whole",
            REVEAL,
            0.3F,
            (mc, a) -> {
               int[] grid = GrimoireRevealScreen.grid();
               int[] f = GrimoireRevealPaint.layout(grid[0], grid[1], GrimoireRevealScreen.shown()).frame();
               HageQa.result(
                  a,
                  id + "_frame_fits_854x480",
                  grid[0] == 854 && grid[1] == 480 && f[0] >= 0 && f[1] >= 0 && f[0] + f[2] <= 854 && f[1] + f[3] <= 480,
                  grid[0] + "x" + grid[1] + " frame " + f[0] + "," + f[1] + " " + f[2] + "x" + f[3]
               );
            }
         );
         viewport(s, id + "_hd_again", 1920, 1080, 3);
         s.action(id + "_let_go", REVEAL, 0.2F, (mc, a) -> GrimoireRevealScreen.qaHold(-1.0));
         s.action(id + "_close", REVEAL, 0.6F, (mc, a) -> ClientAudit.Script.press(mc, 257));
         s.waitFor(id + "_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRevealScreen.due());
         s.action(
            id + "_one_cue",
            GAME,
            0.5F,
            (mc, a) -> HageQa.result(
               a,
               id + "_exactly_one_cue_for_the_reveal",
               this.count(tier.cue) == 1L && this.heard.size() == before * 2L + 1L,
               this.count(tier.cue) + " of " + this.heard.size()
            )
         );
         noMoment(s, id + "_no_moment_after");
         s.action(id + "_again", GAME, 0.2F, (mc, a) -> {
            this.current = id + "_skip";
            HageQa.onServer(mc, p -> {
               PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, id, this.chance), new CustomPacketPayload[0]);
               return null;
            });
         });
         s.waitFor(id + "_again_opens", ANY, 0.0F, 10.0F, mc -> GrimoireRevealScreen.showing());
         s.action(
            id + "_skip",
            REVEAL,
            0.6F,
            (mc, a) -> {
               HageQa.result(
                  a,
                  id + "_still_building_before_the_skip",
                  !GrimoireRevealScreen.allShown() && this.count(tier.cue) == 1L,
                  "t=" + GrimoireRevealScreen.seconds()
               );
               ClientAudit.Script.press(mc, 257);
            }
         );
         s.action(
            id + "_skipped",
            REVEAL,
            1.1F,
            (mc, a) -> HageQa.result(
               a,
               id + "_skip_shows_all_and_stays_open_with_one_cue",
               GrimoireRevealScreen.allShown() && GrimoireRevealScreen.showing() && this.count(tier.cue) == 2L && this.heard.size() == before * 2L + 2L,
               "shown=" + GrimoireRevealScreen.allShown() + " cues=" + this.count(tier.cue) + " of " + this.heard.size()
            )
         );
         s.action(id + "_skip_close", REVEAL, 1.6F, (mc, a) -> ClientAudit.Script.press(mc, 256));
         s.waitFor(id + "_skip_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRevealScreen.due());
         noMoment(s, id + "_no_moment_after_skip");
      }

      s.action(
         "summary",
         GAME,
         1.0F,
         (mc, a) -> {
            NeoForge.EVENT_BUS.unregister(this.onSound);
            HageQa.result(
               a,
               "six_cues_two_per_tier_all_on_ui",
               this.heard.size() == 6
                  && this.heard.stream().allMatch(hx -> hx.source.equals(SoundSource.UI.getName()))
                  && TIERS.stream().allMatch(t -> this.count(t.cue) == 2L),
               this.heard.size() + " cues"
            );
            List<Map<String, Object>> rows = new ArrayList<>();

            for (ReceivedPopupTiersScenario.Heard h : this.heard) {
               Map<String, Object> m = new LinkedHashMap<>();
               m.put("ms", h.ms);
               m.put("id", h.id);
               m.put("source", h.source);
               m.put("stage", h.stage);
               m.put("revealSeconds", h.reveal);
               m.put("revealBurst", h.burst);
               m.put("revealDone", h.done);
               rows.add(m);
               a.log("cue " + new GsonBuilder().create().toJson(m));
            }

            Files.writeString(a.output().resolve("received_cues.json"), new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("heard", rows)));
         }
      );
      s.action("restore", GAME, 0.2F, (mc, a) -> {
         GrimoireRevealScreen.qaHold(-1.0);
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(this.uiBus);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         mc.options.guiScale().set(this.guiScale);
         HageQa.onServer(mc, p -> {
            p.level().getServer().setDifficulty(this.difficulty, true);
            CloverCeremony.qaRestore(p, this.story, this.extra);
            CloverStats.set(p, this.savedStats);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setChanged();
            CloverPages.refresh(p);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(GAME, 0.5F);
   }

   private record Heard(long ms, String id, String source, String stage, double reveal, double burst, double done) {
   }

   private record Tier(String id, int leaves, String cue, double probability, int jewel) {
   }
}
