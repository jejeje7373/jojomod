package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class TowerCeremonySurfaceScenario implements ClientQaScenario {
   private static final int BURST = 6;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(23.5, 4.0, 36.0));
   private final List<ItemStack> slots = new ArrayList<>();
   private final List<TowerCeremonySurfaceScenario.Window> windows = new ArrayList<>();
   private final List<TowerCeremonySurfaceScenario.Sample> samples = new ArrayList<>();
   private final AtomicInteger pending = new AtomicInteger();
   private final TowerCeremonySurfaceScenario.Sweep sweep;
   private String award;
   private long rendered;
   private int window;
   private int burst;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private CameraType camera;
   private CeremonyProgress story;
   private CeremonyProgress extra;
   private CloverPlayerGrimoire books;
   private String quests;
   private int selected;
   private float yaw;
   private float pitch;
   private double mana;
   private boolean battle;

   public TowerCeremonySurfaceScenario() {
      this(TowerCeremonySurfaceScenario.Sweep.ALL);
   }

   public TowerCeremonySurfaceScenario(TowerCeremonySurfaceScenario.Sweep sweep) {
      this.sweep = sweep;
   }

   @Override
   public String description() {
      return "Moving tower book surfaces through orbit, flight, catches and award receipt";
   }

   @Override
   public long timeoutSeconds() {
      return 1000L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("living_participant", ClientAudit.AnyScreen.class, 0.0F, 15.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen);
         }
      });
      s.action("save_participant", GAME, 0.2F, (mc, log) -> {
         this.camera = mc.options.getCameraType();
         this.battle = BattleMode.on();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            this.story = CloverCeremony.progress(p);
            this.extra = CloverCeremony.extraAward(p);
            this.books = CloverPlayerGrimoire.of(p);
            this.mana = CloverMana.current(p);
            this.quests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.selected = p.getInventory().getSelectedSlot();

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.slots.add(p.getInventory().getItem(i).copy());
            }

            return null;
         });
      });
      s.action("observe_original_camera", GAME, 0.0F, (mc, log) -> NeoForge.EVENT_BUS.addListener(event -> this.frame(mc, log)));
      if (this.sweep == TowerCeremonySurfaceScenario.Sweep.LUCK) {
         this.take(s, "luck", true);
         this.take(s, "magna", true);
      } else {
         this.take(s, "magna", true);

         for (GrimoirePoolRules.Entry edition : GrimoirePoolRules.pool()) {
            boolean controlEdition = Set.of("revchi", "yuno", "asta", "luck").contains(edition.id());
            if (!edition.id().equals("magna") && (controlEdition || this.sweep == TowerCeremonySurfaceScenario.Sweep.ALL)) {
               this.take(s, edition.id(), edition.id().equals("luck"));
            }
         }
      }

      s.action("restore_player", GAME, 0.2F, (mc, log) -> {
         mc.options.setCameraType(this.camera);
         if (BattleMode.on() != this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.story, this.extra);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
            QuestQa.load(p, this.quests);

            for (int i = 0; i < this.slots.size(); i++) {
               p.getInventory().setItem(i, this.slots.get(i));
            }

            p.getInventory().setSelectedSlot(this.selected);
            p.getInventory().setChanged();
            CloverMana.set(p, this.mana);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.2F);
   }

   private void take(ClientAudit.Script s, String id, boolean crowd) {
      GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(id);
      double receipt = CeremonySite.receiptTicks(entry.leaf()) / 20.0;
      s.action(id + "_approach", GAME, 0.0F, (mc, log) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.teleport(mc, AISLE.x, AISLE.y, AISLE.z, -90.0F, 0.0F, GameType.ADVENTURE);
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            CloverMana.fill(p);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW.reserve(entry));
            return null;
         });
         this.windows.clear();
         if (crowd) {
            this.windows.add(new TowerCeremonySurfaceScenario.Window("shelves", 13.25));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("orbit_entry", 14.6));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("orbit", 16.3));
            if (id.equals("luck")) {
               this.windows.add(new TowerCeremonySurfaceScenario.Window("luck_orbit_detail", 16.7, 17.45));
            }

            this.windows.add(new TowerCeremonySurfaceScenario.Window("orbit_exit", 17.7));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("fan_out", 18.4));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("travel", 19.65));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("first_catch", 20.48));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("open_pages", 21.3));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("first_read", 21.88));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("friend_flight", 22.55));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("friend_catch", 23.08));
            this.windows.add(new TowerCeremonySurfaceScenario.Window("friend_hold", 23.53));
            if (id.equals("magna")) {
               this.windows.add(new TowerCeremonySurfaceScenario.Window("magna_flight_detail", 23.58, 23.87));
            }
         }

         this.windows.add(new TowerCeremonySurfaceScenario.Window("award_flight", receipt - 0.9));
         this.windows.add(new TowerCeremonySurfaceScenario.Window("award_contact", receipt - 0.12));
         this.windows.add(new TowerCeremonySurfaceScenario.Window("award_hold", receipt + 0.45));
         this.award = id;
         this.window = 0;
         this.burst = 0;
      });
      Predicate<Minecraft> settled = HageQa.settled(AISLE.x, AISLE.z, 2);
      s.waitFor(
         id + "_aisle_candidate_ready",
         GAME,
         0.2F,
         60.0F,
         mc -> settled.test(mc)
            && ClientCeremony.inHall()
            && ClientCeremony.state() != null
            && !ClientCeremony.state().spoken()
            && CeremonyVisuals.lastCastCount() >= 22
            && id.equals(ClientCeremony.book())
      );
      s.command(id + "_same_time", GAME, 0.0F, "time set noon");
      s.action(id + "_talk_with_use", GAME, 0.15F, (mc, log) -> {
         InteractionKeyMappingTriggered click = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(log, id + "_candidate_accepts_use", click.isCanceled(), ClientCeremony.book());
      });
      s.waitFor(id + "_reply", GAME, 0.0F, 8.0F, mc -> ClientCeremony.conversing());
      s.action(id + "_walk_along_aisle", GAME, 0.0F, (mc, log) -> ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), true));
      s.waitFor(id + "_reached_own_floor_mark", GAME, 0.0F, 12.0F, mc -> mc.player.position().distanceTo(CeremonySite.MARK) < 0.55);
      s.action(id + "_release_w", GAME, 0.0F, (mc, log) -> ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), false));
      s.waitFor(
         id + "_authored_participant_camera",
         GAME,
         0.0F,
         20.0F,
         mc -> ClientCeremony.storyActive() && ClientCeremony.currentFrame() != null && mc.getCameraEntity() == mc.player && id.equals(ClientCeremony.book())
      );
      s.waitFor(
         id + "_earned_through_normal_play", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> !ClientCeremony.active() && CloverPlayerGrimoire.is(mc.player, id)
      );
      s.waitFor(id + "_consecutive_frames_saved", ClientAudit.AnyScreen.class, 0.0F, 30.0F, mc -> this.pending.get() == 0);
      s.action(
         id + "_surface_sweep",
         ClientAudit.AnyScreen.class,
         0.0F,
         (mc, log) -> {
            List<TowerCeremonySurfaceScenario.Sample> local = this.samples.stream().filter(f -> id.equals(f.award())).toList();
            boolean consecutive = true;

            for (TowerCeremonySurfaceScenario.Window range : this.windows) {
               List<TowerCeremonySurfaceScenario.Sample> series = local.stream().filter(f -> range.phase().equals(f.phase())).toList();
               if (series.size() >= 6 && (range.extended() || series.size() == 6)) {
                  for (int i = 1; i < series.size(); i++) {
                     if (series.get(i).frame() != series.get(i - 1).frame() + 1L) {
                        consecutive = false;
                     }
                  }
               } else {
                  consecutive = false;
               }
            }

            HageQa.result(
               log,
               id + "_native_camera_and_surfaces",
               consecutive
                  && this.window == this.windows.size()
                  && local.stream().anyMatch(f -> f.sparkles() > 0 && f.books().stream().anyMatch(b -> b.index() == 23)),
               local.size() + " consecutive-burst frames, " + this.window + " completed camera windows"
            );
            Files.writeString(log.output().resolve("tower-surface-frames.json"), new GsonBuilder().create().toJson(this.samples));
            this.award = null;
         }
      );
      HageQa.putAwayReveal(s, id);
   }

   private void frame(Minecraft mc, ClientAudit.Script log) {
      this.rendered++;
      if (this.award != null
         && this.window < this.windows.size()
         && ClientCeremony.storyActive()
         && !ClientCeremony.state().preview()
         && mc.getCameraEntity() == mc.player) {
         TowerCeremonySurfaceScenario.Window current = this.windows.get(this.window);
         double seconds = ClientCeremony.seconds(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
         if (this.burst != 0 || !(seconds < current.start())) {
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            List<TowerCeremonySurfaceScenario.Book> books = new ArrayList<>();

            for (int i = 0; i < 24; i++) {
               CeremonyVisuals.AuraBook info = CeremonyVisuals.auraBook(i);
               if (info != null) {
                  CloverBookAuraPose gpu = CloverBookAura.lastDrawn(CeremonyVisuals.auraId(i));
                  Matrix4fc clip = CloverBookAura.lastClip(CeremonyVisuals.auraId(i));
                  if (gpu != null && clip != null) {
                     List<double[]> xy = new ArrayList<>(8);

                     for (List<Vector3f> side : gpu.surfaces()) {
                        for (Vector3f corner : side) {
                           Vector4f p = clip.transform(new Vector4f(corner, 1.0F));
                           if (!(p.w <= 0.0F)) {
                              xy.add(new double[]{(1.0 + p.x / p.w) * target.width * 0.5, (1.0 - p.y / p.w) * target.height * 0.5});
                           }
                        }
                     }

                     if (xy.size() == 8) {
                        books.add(new TowerCeremonySurfaceScenario.Book(i, info.edition(), info.recipient(), info.foilOnly(), xy));
                     }
                  }
               }
            }

            String file = String.format(Locale.ROOT, "%s_%s_%02d.png", this.award, current.phase(), this.burst);
            Vec3 eye = mc.gameRenderer.mainCamera().position();
            this.samples
               .add(
                  new TowerCeremonySurfaceScenario.Sample(
                     file,
                     this.award,
                     current.phase(),
                     ClientCeremony.shot(),
                     this.rendered,
                     seconds,
                     new double[]{eye.x, eye.y, eye.z},
                     CeremonyVisuals.lastSparkleCount(),
                     books
                  )
               );
            this.pending.incrementAndGet();
            Screenshot.grab(log.output().toFile(), file, target, 1, ignored -> this.pending.decrementAndGet());
            if (++this.burst >= 6 && seconds >= current.end()) {
               this.burst = 0;
               this.window++;
            }
         }
      }
   }

   private record Book(int index, String binding, String actor, boolean foilOnly, List<double[]> corners) {
   }

   private record Sample(
      String file,
      String award,
      String phase,
      String shot,
      long frame,
      double seconds,
      double[] camera,
      int sparkles,
      List<TowerCeremonySurfaceScenario.Book> books
   ) {
   }

   public static enum Sweep {
      ALL,
      CONTROLS,
      LUCK;
   }

   private record Window(String phase, double start, double end) {
      Window(String phase, double start) {
         this(phase, start, start);
      }

      boolean extended() {
         return this.end > this.start;
      }
   }
}
