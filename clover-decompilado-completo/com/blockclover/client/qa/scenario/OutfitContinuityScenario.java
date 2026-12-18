package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.appearance.ClientPlayerPortraits;
import com.blockclover.client.appearance.PlayerPortraitFaces;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.hud.TabListLayer;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.party.PartyPayloads;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class OutfitContinuityScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int ID = 1520000;
   private static final int FRONT = 4;
   private static final int CROWD = 72;
   private static final int DELAY_MS = 300;
   private static final int FRAME_SPIKE_MS = 350;
   private final boolean clientLag;
   private final boolean tab;
   private final List<PlayerInfo> rows = new ArrayList<>();
   private boolean savedTab;
   private int releases;
   private int tabFrames;
   private int lostTab;
   private int faceBuilds;
   private int listedComposed;
   private int listedReleases;
   private int partyStart;
   private int priorTabPlaceholders;
   private int priorPartyPlaceholders;
   private static final int SELF = 76;
   private final List<LivingEntity> actors = new ArrayList<>();
   private final BitSet bodies = new BitSet();
   private final BitSet dressed = new BitSet();
   private final BitSet seen = new BitSet();
   private final CloverAppearance[] submitted = new CloverAppearance[4];
   private final CloverAppearance[] records = new CloverAppearance[3];
   private Method sync;
   private volatile boolean lag;
   private volatile int serverTick;
   private int serverAtStart;
   private int clientAtLastFrame;
   private int clientGap;
   private int spikes;
   private int stalledServerTicks;
   private int frontTier;
   private int farTier;
   private int stillTierChanges;
   private int lastFrontTier = -1;
   private long previousFrame;
   private boolean stalled;
   private int savedFps;
   private int savedFov;
   private int frames;
   private int skin;
   private int missing;
   private int duplicateWork;
   private int prepared;
   private int lastTick;
   private int consecutive;
   private int sameTick;
   private int warm;
   private int maxDressed;
   private int peak;
   private int changedFrame;
   private int stale;
   private int wrong;
   private int stableStart;
   private int crowdComposed;
   private boolean hidden;
   private CameraType camera;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private GameType mode;
   private String phase = "";
   private long start;
   private CloverAppearance previous;
   private CloverAppearance target;

   public OutfitContinuityScenario() {
      this(false);
   }

   public OutfitContinuityScenario(boolean clientLag) {
      this(clientLag, false);
   }

   public OutfitContinuityScenario(boolean clientLag, boolean tab) {
      this.clientLag = clientLag;
      this.tab = tab;
   }

   @Override
   public String description() {
      if (this.tab) {
         return "Hold the live player list at 10 FPS during portrait loading, a clothing change and crowd entry";
      } else {
         return this.clientLag
            ? "Outfit continuity at 10 FPS with 350 ms client frame stalls and normal server ticks"
            : "Outfit continuity through repeated sync, a live change and 72 more avatars at 20 FPS and slow server ticks";
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready", ClientAudit.AnyScreen.class, 0.0F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         return mc.player != null && mc.player.tickCount >= 20 && mc.gui.screen() == null;
      });
      s.action("stand_on_flat", GAME, 0.0F, (mc, a) -> {
         this.sync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
         this.sync.setAccessible(true);
         this.camera = mc.options.getCameraType();
         this.savedFps = (Integer)mc.options.framerateLimit().get();
         this.savedFov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         this.savedTab = mc.options.keyPlayerList.isDown();
         if (this.hidden == this.tab) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.fov().set(62);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            ServerLevel flat = p.level().getServer().overworld();
            int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
            p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 8.0F, true);
            p.setGameMode(this.tab ? GameType.SURVIVAL : GameType.CREATIVE);
            return null;
         });
      });
      s.waitFor(
         "level_ready",
         GAME,
         0.0F,
         20.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD
            && Math.abs(mc.player.getX() - 964.5) < 1.0
            && mc.player.onGround()
            && mc.level.hasChunkAt(mc.player.blockPosition().south(26))
      );
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action("players_and_npc", GAME, 0.4F, (mc, a) -> {
         List<String> outfits = List.of("commoner", "torn_shawl", "hage_linen_apron");

         for (int i = 0; i < 3; i++) {
            this.records[i] = CloverAppearances.rolled(240 + i).with("outfit", outfits.get(i));
            this.add(mc, this.records[i], i * 1.35 - 2.025, 4.3);
         }

         CloverPerson npc = new CloverPerson((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), mc.level);
         npc.setLook("lily");
         this.place(mc, npc, 2.025, 4.3);
         CharacterRenderer.observeAvatarDraws((id, tick, y, clip, pose, part, feet) -> {
            if (this.ours(id)) {
               this.bodies.set(id - 1520000);
            }

            if (this.tab && id == mc.player.getId()) {
               this.bodies.set(76);
            }
         });
         CharacterRenderer.observeSubmittedLooks((id, look) -> {
            if (this.tab && id == mc.player.getId()) {
               this.dressed.set(76);
            }

            if (this.ours(id)) {
               this.dressed.set(id - 1520000);
               if (id - 1520000 < 4) {
                  this.submitted[id - 1520000] = look;
               }
            }
         });
         if (this.tab) {
            AppearanceTextures.addReleaseListener(keys -> this.releases = this.releases + keys.size());
         }

         if (this.clientLag) {
            NeoForge.EVENT_BUS.addListener(event -> this.stallClient(mc));
         } else {
            NeoForge.EVENT_BUS.addListener(event -> {
               if (this.lag) {
                  this.serverTick++;
                  delay(300);
               }
            });
         }

         NeoForge.EVENT_BUS.addListener(e -> {
            if (!this.actors.isEmpty()) {
               this.frame(mc, a);
            }
         });
      });
      s.waitFor("four_dressed", GAME, 0.0F, 20.0F, mc -> this.warm >= 6);
      s.action(
         "lag_and_repeat_sync",
         GAME,
         0.0F,
         (mc, a) -> {
            mc.options.framerateLimit().set(this.clientLag ? 10 : 20);
            this.lag = true;
            this.begin("equal");
            this.previousFrame = System.nanoTime();
            this.clientAtLastFrame = mc.player.tickCount;
            this.serverAtStart = mc.getSingleplayerServer().getTickCount();
            this.prepared = AppearanceTextures.stats().composedSinceClear();
            if (this.tab) {
               for (int i = 0; i < 3; i++) {
                  this.list(mc, i, this.records[i]);
               }

               UUID self = mc.player.getUUID();
               UUID peer = this.actors.get(1).getUUID();
               this.partyStart = PlayerPortraitFaces.buildsSinceClear();
               ClientParties.stage(
                  new PartyPayloads.StatePayload(
                     self,
                     List.of(new PartyPayloads.Member(self, mc.player.getGameProfile().name(), true), new PartyPayloads.Member(peer, profile(1).name(), true)),
                     List.of(),
                     List.of(),
                     ClientParties.size()
                  ),
                  List.of(),
                  List.of(new PartyPayloads.Frame(peer, 62.0F, 80.0F, 140.0F, 202.0F, 41, 0))
               );
               mc.options.keyPlayerList.setDown(true);
            }
         }
      );
      s.waitFor("same_sync", GAME, 0.0F, 12.0F, mc -> {
         try {
            for (int i = 0; i < this.records.length; i++) {
               this.send(this.actors.get(i), this.records[i]);
            }
         } catch (ReflectiveOperationException var3) {
            throw new IllegalStateException(var3);
         }

         return this.frames >= 18 && (this.clientLag || this.serverTick >= 2);
      });
      s.action("cold_replacement", GAME, 0.0F, (mc, a) -> {
         this.duplicateWork = AppearanceTextures.stats().composedSinceClear() - this.prepared;
         if (this.tab) {
            TabListLayer.FaceStats faces = TabListLayer.faceStats();
            HageQa.result(a, "tab_equal_looks", complete(faces) && faces.scheduled() == 4 && this.releases == 0, faces + " worldReleases=" + this.releases);
            this.checkParty(a, 1);
            this.priorTabPlaceholders = faces.placeholders();
            this.priorPartyPlaceholders = PlayerPortraitFaces.placeholdersSinceClear();
            this.faceBuilds = faces.scheduled();
         }

         this.previous = this.submitted[1];
         this.records[1] = this.records[1].with("outfit", "old_woman");
         this.send(this.actors.get(1), this.records[1]);
         this.target = ClientAppearances.effective(this.actors.get(1).getUUID());
         this.begin("swap");
      });
      s.waitFor("new_outfit_visible", GAME, 0.0F, 15.0F, mc -> this.changedFrame > 0 && this.frames >= 12);
      if (this.tab) {
         s.action("list_distant_players", GAME, 0.0F, (mc, a) -> {
            TabListLayer.FaceStats faces = TabListLayer.faceStats();
            HageQa.result(a, "one_changed_face", complete(faces) && faces.scheduled() == this.faceBuilds + 1, faces.toString());
            this.checkParty(a, 2);
            int blankTab = faces.placeholders() - this.priorTabPlaceholders;
            int blankParty = PlayerPortraitFaces.placeholdersSinceClear() - this.priorPartyPlaceholders;
            HageQa.result(a, "no_placeholder_during_swap", blankTab == 0 && blankParty == 0, "tab=" + blankTab + " party=" + blankParty);
            this.listedComposed = AppearanceTextures.stats().composedSinceClear();
            this.listedReleases = this.releases;

            for (int i = 0; i < 72; i++) {
               this.list(mc, 4 + i, CloverAppearances.rolled(6000 + i));
            }

            this.begin("listed");
         });
         s.waitFor("tab_settled", GAME, 0.0F, 24.0F, mc -> this.frames >= 32 && complete(TabListLayer.faceStats()));
         s.action(
            "portrait_isolation",
            GAME,
            0.0F,
            (mc, a) -> {
               TabListLayer.FaceStats faces = TabListLayer.faceStats();
               int work = AppearanceTextures.stats().composedSinceClear() - this.listedComposed;
               HageQa.result(
                  a,
                  "cold_roster_leaves_world_alone",
                  faces.scheduled() >= this.rows.size() + 1 && work == 0 && this.releases == this.listedReleases,
                  faces + " newWorldTextures=" + work + " worldReleases=" + (this.releases - this.listedReleases)
               );
               this.faceBuilds = faces.scheduled();
            }
         );
      }

      if (this.clientLag) {
         s.action("cross_far_switch", GAME, 0.0F, (mc, a) -> {
            this.frontTier = CharacterRenderer.drawnTier(1520002);
            this.movePeer(mc, 26.0);
            this.begin("far");
         });
         s.waitFor("far_ready", GAME, 0.0F, 10.0F, mc -> this.frames >= 6 && CharacterRenderer.drawnTier(1520002) > this.frontTier);
         s.action("cross_back", GAME, 0.0F, (mc, a) -> {
            this.farTier = CharacterRenderer.drawnTier(1520002);
            this.movePeer(mc, 4.3);
            this.begin("near");
         });
         s.waitFor("near_ready", GAME, 0.0F, 10.0F, mc -> this.frames >= 6 && CharacterRenderer.drawnTier(1520002) == this.frontTier);
      }

      s.action("crowd_joins", GAME, 0.0F, (mc, a) -> {
         for (int i = 0; i < 72; i++) {
            this.add(mc, CloverAppearances.rolled(6000 + i), (i % 18 - 8.5) * 1.5, 18 + i / 18 * 2);
         }

         this.begin("crowd");
         this.start = System.nanoTime();
      });
      s.waitFor("crowd_window", GAME, 0.0F, 35.0F, mc -> this.frames >= 42 && this.seen.cardinality() >= this.expectedActors());
      s.action(
         "report",
         GAME,
         0.0F,
         (mc, a) -> {
            AppearanceTextures.Stats stats = AppearanceTextures.stats();
            a.log(
               "crowd frames="
                  + this.frames
                  + " elapsedMs="
                  + (System.nanoTime() - this.start) / 1000000L
                  + " fpsCap="
                  + mc.options.framerateLimit().get()
                  + " serverDelayMs="
                  + (this.clientLag ? 0 : 300)
                  + " totalSeen="
                  + this.seen.cardinality()
                  + " maxDressed="
                  + this.maxDressed
                  + " peakCached="
                  + this.peak
                  + " "
                  + stats
                  + " "
                  + CharacterRenderer.stats()
            );
            if (this.clientLag) {
               HageQa.result(
                  a,
                  "client_frame_stalls",
                  this.spikes >= 7 && this.clientGap >= 5 && this.stalledServerTicks >= this.spikes * 3,
                  "spikes=" + this.spikes + " maxClientTicks=" + this.clientGap + " serverTicksDuringSleeps=" + this.stalledServerTicks
               );
               HageQa.result(
                  a,
                  "distance_only_lod",
                  this.farTier > this.frontTier && this.stillTierChanges == 0,
                  "near=" + this.frontTier + " far=" + this.farTier + " stationaryChanges=" + this.stillTierChanges
               );
            } else {
               HageQa.result(a, "multiple_frames_one_tick", this.sameTick >= 3, "max=" + this.sameTick);
            }

            HageQa.result(a, "same_sync_no_recompose", this.duplicateWork == 0, "textures=" + this.duplicateWork);
            HageQa.result(
               a,
               "swap_completed",
               this.changedFrame > 0 && this.wrong == 0 && !this.target.equals(this.previous),
               "newFrame=" + this.changedFrame + " retained=" + this.stale + " wrong=" + this.wrong
            );
            HageQa.result(a, "no_skin_after_dressing", this.skin == 0, "vanillaSubmits=" + this.skin);
            HageQa.result(a, "no_lost_bodies", this.missing == 0, "missing=" + this.missing);
            HageQa.result(a, "whole_crowd", this.maxDressed == this.expectedActors(), "max=" + this.maxDressed);
            if (this.tab) {
               TabListLayer.FaceStats faces = TabListLayer.faceStats();
               HageQa.result(
                  a,
                  "live_tab_every_frame",
                  this.tabFrames >= 116 && this.lostTab == 0,
                  "frames=" + this.tabFrames + " misses=" + this.lostTab + " " + TabListLayer.shownState()
               );
               HageQa.result(
                  a,
                  "warm_tab_reused",
                  complete(faces) && faces.scheduled() == this.faceBuilds,
                  faces + " beforeTracking=" + this.faceBuilds + " worldReleases=" + this.releases
               );
               HageQa.result(
                  a,
                  "warm_party_reused",
                  PlayerPortraitFaces.buildsSinceClear() == this.partyStart + 2,
                  "partyBuilds=" + (PlayerPortraitFaces.buildsSinceClear() - this.partyStart)
               );
            }

            HageQa.result(
               a,
               "steady_outfits_cached",
               this.stableStart > 0 && this.stableStart == stats.composedSinceClear(),
               "at20=" + this.stableStart + " end=" + stats.composedSinceClear()
            );
            RemotePlayer actor = (RemotePlayer)this.actors.get(1);
            boolean cold = !CharacterRenderer.isReady(this.target, 0);
            AvatarRenderer<AbstractClientPlayer> renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(actor);
            AvatarRenderState portrait = CharacterRenderer.guiPreview(() -> (AvatarRenderState)renderer.createRenderState(actor, 1.0F));
            CharacterRenderer.CharacterLook borrowed = (CharacterRenderer.CharacterLook)portrait.getRenderData(CharacterRenderer.LOOK);
            HageQa.result(
               a,
               "live_portrait_while_full_detail_loads",
               cold && borrowed != null && this.target.equals(borrowed.appearance()),
               "cold=" + cold + " portraitTier=" + (borrowed == null ? -1 : borrowed.tier())
            );
            this.crowdComposed = stats.composedSinceClear() - this.prepared - this.duplicateWork;
            if (this.clientLag) {
               this.phase = "";
               this.lag = false;
            } else {
               this.begin("reload");
               AppearanceTextures.clear();
            }
         }
      );
      if (!this.clientLag) {
         s.waitFor("reloaded_pages", GAME, 0.0F, 20.0F, mc -> this.frames >= 10 && AppearanceTextures.stats().composedSinceClear() >= this.crowdComposed - 10);
      }

      s.action(
         "release_actors",
         GAME,
         0.0F,
         (mc, a) -> {
            this.lag = false;
            this.phase = "";
            if (!this.clientLag) {
               HageQa.result(
                  a,
                  "reload_held_outfits",
                  this.skin == 0 && this.missing == 0,
                  "skin=" + this.skin + " missing=" + this.missing + " " + CharacterRenderer.stats()
               );
            }

            this.restore(mc);
            AppearanceTextures.clear();
         }
      );
      s.waitFor("crowd_gpu_pages_released", ClientAudit.InLevel.class, 0.3F, 10.0F, mc -> CharacterRenderer.stats().gpuTextures() < 50);
      s.action("after_leave", ClientAudit.InLevel.class, 0.0F, (mc, a) -> a.log("released " + CharacterRenderer.stats()));
      s.done(ClientAudit.InLevel.class, 0.3F);
   }

   private boolean ours(int id) {
      return id >= 1520000 && id < 1520000 + this.actors.size();
   }

   private int expectedActors() {
      return 76 + (this.tab ? 1 : 0);
   }

   private static boolean complete(TabListLayer.FaceStats faces) {
      return faces.pending() == 0 && faces.scheduled() == faces.slots() && faces.uploaded() == faces.slots();
   }

   private void checkParty(ClientAudit.Script a, int expected) {
      int builds = PlayerPortraitFaces.buildsSinceClear() - this.partyStart;
      boolean visible = PartyFrames.visibleCount() == 1 && PartyFrames.rect() != null && !PartyFrames.hiddenByTabList();
      boolean ready = PlayerPortraitFaces.ready(ClientPlayerPortraits.keyOf(this.actors.get(1).getUUID()));
      HageQa.result(a, "party_portrait_" + expected, visible && ready && builds == expected, "visible=" + visible + " ready=" + ready + " builds=" + builds);
   }

   private void movePeer(Minecraft mc, double distance) {
      LivingEntity peer = this.actors.get(2);
      peer.snapTo(mc.player.getX() + 0.675, mc.player.getY(), mc.player.getZ() + distance, 180.0F, 0.0F);
      peer.setOldPosAndRot();
   }

   private static void delay(int ms) {
      try {
         Thread.sleep(ms);
      } catch (InterruptedException var2) {
         Thread.currentThread().interrupt();
      }
   }

   private void stallClient(Minecraft mc) {
      if (this.lag) {
         String server = this.phase;

         this.stalled = switch (server) {
            case "equal" -> this.frames == 6;
            case "swap", "far", "near" -> this.frames == 0;
            case "listed" -> this.frames == 2 || this.frames == 26;
            case "crowd" -> this.frames == 2 || this.frames == 10 || this.frames == 22 || this.frames == 30 || this.frames == 38;
            default -> false;
         };
         if (this.stalled) {
            IntegratedServer server = mc.getSingleplayerServer();
            int before = server.getTickCount();
            delay(350);
            this.stalledServerTicks = this.stalledServerTicks + (server.getTickCount() - before);
            this.spikes++;
         }
      }
   }

   private void begin(String name) {
      this.phase = name;
      this.frames = 0;
   }

   private void frame(Minecraft mc, ClientAudit.Script a) {
      if (this.phase.isEmpty()) {
         this.warm = this.dressed.cardinality() == 4 + (this.tab ? 1 : 0) ? this.warm + 1 : 0;
      } else {
         this.frames++;
         int tick = this.clientLag ? mc.getSingleplayerServer().getTickCount() - this.serverAtStart : this.serverTick;
         this.consecutive = tick == this.lastTick ? this.consecutive + 1 : 1;
         this.lastTick = tick;
         if (tick > 0) {
            this.sameTick = Math.max(this.sameTick, this.consecutive);
         }

         BitSet uncovered = (BitSet)this.seen.clone();
         uncovered.andNot(this.dressed);
         BitSet absent = (BitSet)uncovered.clone();
         absent.andNot(this.bodies);
         uncovered.and(this.bodies);
         this.skin = this.skin + uncovered.cardinality();
         this.missing = this.missing + absent.cardinality();
         this.maxDressed = Math.max(this.maxDressed, this.dressed.cardinality());
         this.peak = Math.max(this.peak, AppearanceTextures.stats().looks());
         if (this.phase.equals("crowd") && this.frames == 20) {
            this.stableStart = AppearanceTextures.stats().composedSinceClear();
         }

         if (this.phase.equals("swap") && this.dressed.get(1)) {
            if (this.target.equals(this.submitted[1])) {
               if (this.changedFrame == 0) {
                  this.changedFrame = this.frames;
               }
            } else if (this.changedFrame == 0 && this.previous.equals(this.submitted[1])) {
               this.stale++;
            } else {
               this.wrong++;
            }
         }

         String label = this.phase + "_" + this.frames;
         String list = "";
         if (this.tab) {
            TabListLayer.ShownState state = TabListLayer.shownState();
            this.tabFrames++;
            if (!mc.options.keyPlayerList.isDown()
               || !TabListLayer.enabled()
               || TabListLayer.qaForcedOpen()
               || state == null
               || !state.open()
               || state.players() != this.rows.size() + 1
               || state.drawn() != state.players()
               || state.placed() != state.players()) {
               this.lostTab++;
            }

            TabListLayer.FaceStats faces = TabListLayer.faceStats();
            list = " listed="
               + (state == null ? 0 : state.drawn())
               + " builds="
               + faces.scheduled()
               + " uploads="
               + faces.uploaded()
               + " pending="
               + faces.pending()
               + " releases="
               + this.releases
               + " partyBuilds="
               + (PlayerPortraitFaces.buildsSinceClear() - this.partyStart);
         }

         long now = System.nanoTime();
         int ticks = mc.player.tickCount - this.clientAtLastFrame;
         this.clientGap = Math.max(this.clientGap, ticks);
         this.clientAtLastFrame = mc.player.tickCount;
         int selected = CharacterRenderer.selectedTier(1520002);
         if (this.clientLag && this.phase.equals("crowd") && this.lastFrontTier != selected) {
            this.stillTierChanges++;
         }

         this.lastFrontTier = selected;
         a.log(
            "frame="
               + label
               + " tick="
               + tick
               + " ns="
               + now
               + " dressed="
               + this.dressed.cardinality()
               + " prior="
               + this.seen.cardinality()
               + " skin="
               + uncovered
               + " absent="
               + absent
               + " center="
               + (this.dressed.get(1) ? this.submitted[1].outfit() : "-")
               + " composed="
               + AppearanceTextures.stats().composedSinceClear()
               + " elapsedMs="
               + (now - this.previousFrame) / 1000000L
               + " stallMs="
               + (this.stalled ? 350 : 0)
               + " clientTicks="
               + ticks
               + " selected="
               + selected
               + " drawn="
               + CharacterRenderer.drawnTier(1520002)
               + list
         );
         this.previousFrame = now;
         if (this.phase.equals("equal") && this.frames >= 7 && this.frames <= 9
            || this.phase.equals("swap") && this.frames <= 7
            || (this.phase.equals("far") || this.phase.equals("near")) && this.frames <= 3
            || this.phase.equals("reload") && this.frames <= 4
            || this.phase.equals("listed") && (this.frames == 3 || this.frames == 27)
            || this.phase.equals("crowd") && (this.frames <= 9 || this.frames >= 30 && this.frames <= 36)) {
            a.captureFrame(mc, label);
         }
      }

      this.seen.or(this.dressed);
      this.bodies.clear();
      this.dressed.clear();
   }

   private static GameProfile profile(int index) {
      return new GameProfile(new UUID(412L, index + 1), "Look" + index);
   }

   private void list(Minecraft mc, int index, CloverAppearance look) {
      PlayerInfo info = new PlayerInfo(profile(index), false);
      this.rows.add(info);
      mc.getConnection().getListedOnlinePlayers().add(info);
      portrait(info.getProfile().id(), look);
   }

   private static void portrait(UUID id, CloverAppearance look) {
      ClientPlayerPortraits.put(id, PlayerPortraitKey.of(look, ClientAppearances.race(id), id, ClientAppearances.squad(id)));
   }

   private void add(Minecraft mc, CloverAppearance look, double x, double z) throws ReflectiveOperationException {
      RemotePlayer player = new RemotePlayer(mc.level, profile(this.actors.size()));
      this.place(mc, player, x, z);
      this.send(player, look);
   }

   private void send(LivingEntity player, CloverAppearance look) throws ReflectiveOperationException {
      this.sync.invoke(null, new AppearanceSyncPayload(player.getUUID(), look), null);
      if (this.tab) {
         portrait(player.getUUID(), look);
      }
   }

   private void place(Minecraft mc, LivingEntity actor, double x, double z) {
      int id = 1520000 + this.actors.size();
      if (mc.level.getEntity(id) != null) {
         throw new IllegalStateException("Occupied actor id " + id);
      } else {
         actor.setId(id);
         actor.snapTo(mc.player.getX() + x, mc.player.getY(), mc.player.getZ() + z, 180.0F, 0.0F);
         actor.setYHeadRot(180.0F);
         actor.setYBodyRot(180.0F);
         actor.setOnGround(true);
         mc.level.addEntity(actor);
         this.actors.add(actor);
      }
   }

   private void restore(Minecraft mc) throws Exception {
      this.lag = false;
      CharacterRenderer.observeAvatarDraws(null);
      CharacterRenderer.observeSubmittedLooks(null);

      for (LivingEntity actor : this.actors) {
         if (mc.level != null && mc.level.getEntity(actor.getId()) == actor) {
            mc.level.removeEntity(actor.getId(), RemovalReason.DISCARDED);
         }
      }

      this.actors.clear();
      if (!this.rows.isEmpty()) {
         mc.options.keyPlayerList.setDown(this.savedTab);
         ClientParties.clear();
         ClientPlayerPortraits.clear();
         if (mc.getConnection() != null) {
            mc.getConnection().getListedOnlinePlayers().removeAll(this.rows);
         }

         this.rows.clear();
      }

      if (this.camera != null) {
         mc.options.framerateLimit().set(this.savedFps);
         mc.options.fov().set(this.savedFov);
         mc.options.setCameraType(this.camera);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         this.camera = null;
      }

      if (this.home != null) {
         HageQa.onServer(mc, p -> {
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
         this.home = null;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         this.restore(mc);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
