package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.encounter.FightGroups;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.party.FightLoadParties;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class MixedServerLoad {
   private static final boolean FIGHT_TRIOS = Boolean.parseBoolean(System.getenv("CLOVER_QA_FIGHT_TRIOS"));
   private static final int[] SIZES = Arrays.stream(System.getenv().getOrDefault("CLOVER_QA_LOAD_COUNTS", FIGHT_TRIOS ? "300" : "20,100,200,300").split(","))
      .mapToInt(Integer::parseInt)
      .toArray();
   private static final int WARM = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_LOAD_WARM", "200"));
   private static final int WINDOW = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_LOAD_WINDOW", "600"));
   private static final List<String> SITES = List.of("f_s1", "f_w1", "f_se1");
   private static final Strike TAP = Strike.hand(1.0, 1, 0.0);
   private final List<MixedServerLoad.Actor> actors = new ArrayList<>();
   private final List<Map<String, Object>> windows = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final long[] times = new long[WINDOW];
   private MixedServerLoad.Counters actions = new MixedServerLoad.Counters();
   private final List<ChunkPos> preloadTickets = new ArrayList<>();
   private CompletableFuture<?> preload;
   private final List<List<Vec3>> lanes = new ArrayList<>();
   private int cohortHarvests;
   private int cohortReplies;
   private int storyStarts;
   private ServerLevel hage;
   private ServerSocketChannel listener;
   private int cohort;
   private int tick;
   private int round;
   private int age;
   private int cursor;
   private long started;
   private long bytesAtStart;
   private long closedBytes;
   private MixedServerLoad.Phase phase = MixedServerLoad.Phase.SETUP;
   private boolean bossTrios;
   private FightLoadProfile fightProfile;

   static void register() {
      if (FIGHT_TRIOS && !Arrays.equals(SIZES, new int[]{300})) {
         throw new IllegalArgumentException("Fight trios require 300 players");
      } else if (SIZES.length != 0 && SIZES[0] >= 8 && SIZES[SIZES.length - 1] <= 300 && WARM >= 20 && WINDOW >= 40 && WINDOW <= 1800) {
         for (int i = 1; i < SIZES.length; i++) {
            if (SIZES[i - 1] >= SIZES[i]) {
               throw new IllegalArgumentException("Load counts must increase");
            }
         }

         MixedServerLoad bench = new MixedServerLoad();
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, bench::pre);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, bench::post);
      } else {
         throw new IllegalArgumentException("Load QA needs 8..300 actors, >=20 warm ticks and 40..1800 ticks per window");
      }
   }

   private void pre(Pre event) {
      if (this.phase != MixedServerLoad.Phase.DONE) {
         MinecraftServer server = event.getServer();
         this.started = System.nanoTime();

         try {
            if (this.hage == null) {
               if (!server.isDedicatedServer()) {
                  throw new IllegalStateException("Dedicated QA only");
               }

               this.hage = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
               if (FIGHT_TRIOS) {
                  this.hage.getGameRules().set(GameRules.MAX_ENTITY_CRAMMING, 0, server);
               }

               this.listener = LoadClientConnection.listen();
               List<CompletableFuture<?>> loading = new ArrayList<>();

               for (String site : SITES) {
                  Vec3 field = Objects.requireNonNull(FarmSites.row(site, "tato")).work().get(1);
                  ChunkPos chunk = ChunkPos.containing(BlockPos.containing(field));
                  this.preloadTickets.add(chunk);
                  loading.add(this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, chunk, 3));
               }

               this.preload = CompletableFuture.allOf(loading.toArray(CompletableFuture[]::new));
            }

            if (this.lanes.isEmpty()) {
               if (!this.preload.isDone()) {
                  return;
               }

               this.preload.join();

               for (String site : SITES) {
                  this.prepareLanes(site);
               }

               this.report.put("verifiedGroundLanesPerSite", this.lanes.stream().map(List::size).toList());
            }

            if (this.phase == MixedServerLoad.Phase.WRITE) {
               return;
            }

            if (this.phase == MixedServerLoad.Phase.SETUP && this.actors.size() < SIZES[this.cohort]) {
               MixedServerLoad.Actor actor = new MixedServerLoad.Actor(this.actors.size(), this.lanes);
               this.join(actor, false);
               this.actors.add(actor);
               if (FIGHT_TRIOS && actor.index % 3 == 2) {
                  MixedServerLoad.Actor leader = this.actors.get(actor.index - 2);
                  FightLoadParties.form(leader.player, this.actors.get(actor.index - 1).player, actor.player);
                  this.spawnRival(leader);
               }
            }

            for (MixedServerLoad.Actor actor : this.actors) {
               this.act(actor);
            }

            if ((this.phase == MixedServerLoad.Phase.OFF || this.phase == MixedServerLoad.Phase.ON) && this.tick % 100 == 25) {
               MixedServerLoad.Actor a;
               do {
                  a = this.actors.get(this.cursor++ % this.actors.size());
               } while (a.farmer() || a.fighter());

               this.leave(a);
               this.join(a, true);
            }

            this.age++;
         } catch (Exception var8) {
            this.fail(server, var8);
         }
      }
   }

   private void prepareLanes(String site) {
      Vec3 field = Objects.requireNonNull(FarmSites.row(site, "tato")).work().get(1);
      int x0 = (int)Math.floor(field.x);
      int z0 = (int)Math.floor(field.z);
      List<Vec3> choices = new ArrayList<>();

      for (int x = x0 - 32; x <= x0 + 32; x += 3) {
         for (int z = z0 - 32; z <= z0 + 32; z += 6) {
            if ((Math.abs(x - x0) >= 6 || Math.abs(z - z0) >= 8) && this.hage.hasChunk(x >> 4, z >> 4) && this.hage.hasChunk(x >> 4, z + 3 >> 4)) {
               int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
               if (!(Math.abs(y - field.y) > 5.0)) {
                  BlockPos feet = new BlockPos(x, y, z);
                  boolean passable = true;

                  for (int step = 0; step <= 3; step++) {
                     BlockPos at = feet.offset(0, 0, step);
                     if (!this.hage.isEmptyBlock(at)
                        || !this.hage.isEmptyBlock(at.above())
                        || !this.hage.getBlockState(at.below()).isFaceSturdy(this.hage, at.below(), Direction.UP)) {
                        passable = false;
                        break;
                     }
                  }

                  if (passable) {
                     Vec3 start = Vec3.atBottomCenterOf(feet);
                     if (SiteGround.reachableOnFoot(this.hage, start, start.add(0.0, 0.0, 3.0))) {
                        choices.add(start);
                     }
                  }
               }
            }
         }
      }

      if (choices.size() < 8) {
         throw new IllegalStateException("Insufficient walkable ground at " + site);
      } else {
         for (int i = 0; i < choices.size(); i += 3) {
            BlockPos doorAt = BlockPos.containing((Position)choices.get(i)).offset(0, 0, 3);
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            this.hage.setBlock(doorAt, door, 2);
            this.hage.setBlock(doorAt.above(), (BlockState)door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
         }

         if (FIGHT_TRIOS) {
            Vec3 apron = field.add(0.0, 0.08, -2.45);

            for (int offset = -6; offset <= 6; offset += 3) {
               Vec3 stand = SiteGround.near(this.hage, apron.add(offset, 0.0, 0.0), 6, FighterKits.dimensions("bandit"));
               if (stand != null && stand.distanceToSqr(apron) <= 196.0 && !choices.contains(stand)) {
                  choices.add(stand);
               }
            }
         }

         this.lanes.add(choices);
      }
   }

   private void join(MixedServerLoad.Actor a, boolean returning) throws Exception {
      MinecraftServer server = this.hage.getServer();
      GameProfile profile = new GameProfile(new UUID(4849338130719965184L, a.index + 1L), "CloverLoad" + a.index);
      ClientInformation info = ClientInformation.createDefault();
      var p = new ServerPlayer(server, this.hage, profile, info) {
         {
            Objects.requireNonNull(MixedServerLoad.this);
         }
      };
      if (returning) {
         CompoundTag tag = (CompoundTag)server.getPlayerList().loadPlayerData(p.nameAndId()).orElseThrow();
         p.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
         if (!CloverStats.rollDone(p)) {
            throw new IllegalStateException("Lost saved character on rejoin");
         }
      }

      EventHooks.firePlayerLoadingEvent(p, server.getPlayerList(), p.getStringUUID());
      p.setData(CloverAttachments.HAGE_PLACED, true);
      p.snapTo(a.home, 0.0F, 0.0F);
      a.link = LoadClientConnection.open(server, this.listener);
      server.getPlayerList().placeNewPlayer(a.link, p, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      p.connection.markClientLoaded();
      a.player = p;
      if (FIGHT_TRIOS && !a.fighter()) {
         p.setInvulnerable(true);
      }

      if (!returning) {
         CloverStats.setRace(p, "human", "commoner");
      }

      boolean startedStory = QuestService.begin(p);
      if (startedStory || !returning && QuestService.state(p) != null && QuestService.state(p).started) {
         this.storyStarts++;
      }

      if (QuestService.state(p) != null && QuestService.state(p).started) {
         if (a.fighter() && (!FIGHT_TRIOS || returning)) {
            this.spawnRival(a);
         }

         this.actions.logins++;
      } else {
         throw new IllegalStateException("Quest did not start");
      }
   }

   private void spawnRival(MixedServerLoad.Actor a) {
      a.rival = Objects.requireNonNull(
         FighterKits.spawnEncounter(this.hage, "bandit", 1, a.home.add(0.0, 0.0, 1.0), 0.0F, a.player.getUUID(), "load_spar", null, false, a.player)
      );
   }

   private void act(MixedServerLoad.Actor a) {
      ServerPlayer p = a.player;
      a.link.advance(p);
      int local = this.age + a.index * 7;
      if (a.farmer()) {
         if (local % 8 == 0) {
            FarmMotionPayload motion = CloverFarming.motion(p);
            if (motion.startTick() < 0L) {
               boolean ripe = "harvest".equals(motion.task());
               Vec3 aim = (ripe ? a.row.ripe() : a.row.work()).get(1).add(0.0, ripe ? 0.42 : 0.15, 0.0).subtract(p.getEyePosition());
               p.setYRot((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
               p.setXRot((float)(-Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z)))));
               if (CloverFarming.use(p, null) && CloverFarming.motion(p).startTick() >= 0L) {
                  this.actions.farmStarted++;
               }
            }

            int visits = ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).visits();
            this.actions.harvested = this.actions.harvested + (visits - a.harvests);
            a.harvests = visits;
         }
      } else if (a.fighter()) {
         if (local % 15 == 0 && a.rival != null && a.rival.isAlive()) {
            if (p.getHealth() < p.getMaxHealth()) {
               this.actions.npcReplies++;
            }

            p.setHealth(p.getMaxHealth());
            a.rival.setHealth(a.rival.getMaxHealth());
            if (p.distanceToSqr(a.rival) <= 16.0 && Combat.strike(p, a.rival, TAP)) {
               this.actions.landed++;
            }
         }
      } else {
         Vec3 before = p.position();
         double z = a.home.z + 1.5 + 1.5 * Math.sin(local * 0.08);
         p.connection.handleMovePlayer(new Pos(a.home.x, a.home.y, z, true, false));
         if (p.position().distanceToSqr(before) > 1.0E-6) {
            this.actions.moved++;
         }
      }

      if (local % 100 == 0) {
         boolean wasOpen = QuestService.state(p).journalOpened;
         if (QuestService.event(p, "open_journal", null) && QuestService.state(p).journalOpened) {
            this.actions.journals++;
            if (!wasOpen) {
               this.actions.journalChanges++;
            }
         }
      }
   }

   private void leave(MixedServerLoad.Actor a) {
      this.hage.getServer().getPlayerList().remove(a.player);
      if (a.rival != null) {
         a.rival.discard();
      }

      this.closedBytes = this.closedBytes + a.link.receivedBytes();
      a.link.closePair();
      this.actions.logouts++;
   }

   private void post(Post event) {
      long elapsed = System.nanoTime() - this.started;
      if (this.phase != MixedServerLoad.Phase.DONE) {
         MinecraftServer server = event.getServer();

         try {
            switch (this.phase) {
               case SETUP:
                  if (this.actors.size() == SIZES[this.cohort]) {
                     this.releasePreloadTickets();
                     this.phase = MixedServerLoad.Phase.WARMUP;
                     this.tick = 0;
                  }
                  break;
               case WARMUP:
                  if (++this.tick < WARM) {
                     return;
                  }

                  if (FIGHT_TRIOS) {
                     String name = this.bossTrios ? "boss" : "road";
                     this.report.put(name + "Semantics", this.checkFightTrios());
                     this.phase = MixedServerLoad.Phase.OFF;
                     this.resetWindow();
                     this.fightProfile = new FightLoadProfile();
                     this.fightProfile.start();
                     return;
                  }

                  if (this.cohort == 0) {
                     this.report.put("codec_census_check", PerfTrafficAudit.run(this.hage, BlockPos.containing(this.actors.get(1).home)));
                  }

                  this.phase = MixedServerLoad.Phase.OFF;
                  this.resetWindow();
                  break;
               case OFF:
               case ON:
                  this.times[this.tick++] = elapsed;
                  if (this.tick < WINDOW) {
                     return;
                  }

                  if (FIGHT_TRIOS) {
                     String name = this.bossTrios ? "boss" : "road";

                     try (FightLoadProfile recording = this.fightProfile) {
                        this.report.put(name + "Profile", recording.finish(name, this.tick));
                     }

                     this.fightProfile = null;
                     this.finishWindow();
                     this.windows.getLast().put("encounter", name);
                     this.windows.getLast().put("partyGroups", this.actors.size() / 3);
                     if (this.bossTrios) {
                        this.phase = MixedServerLoad.Phase.WRITE;
                     } else {
                        this.bossTrios = true;

                        for (MixedServerLoad.Actor a : this.actors) {
                           if (a.fighter()) {
                              a.rival.teleportTo(a.home.x, a.home.y, a.home.z + 1.0);
                              FightGroups.claimBoss(a.rival, a.player);
                           }
                        }

                        this.phase = MixedServerLoad.Phase.WARMUP;
                     }

                     this.resetWindow();
                     return;
                  }

                  this.finishWindow();
                  if (this.phase == MixedServerLoad.Phase.OFF) {
                     command(server, "on");
                     this.phase = MixedServerLoad.Phase.ON;
                     this.round = 0;
                  } else if (++this.round == 3) {
                     command(server, "off");
                     if (WINDOW >= 600 && (this.cohortHarvests == 0 || this.cohortReplies == 0 || this.storyStarts < this.actors.size())) {
                        throw new IllegalStateException(
                           "Incomplete gameplay at "
                              + this.actors.size()
                              + " players: harvests="
                              + this.cohortHarvests
                              + ", fighter damage responses="
                              + this.cohortReplies
                              + ", story starts="
                              + this.storyStarts
                        );
                     }

                     this.cohortHarvests = this.cohortReplies = 0;
                     if (++this.cohort == SIZES.length) {
                        this.phase = MixedServerLoad.Phase.WRITE;
                     } else {
                        this.phase = MixedServerLoad.Phase.SETUP;
                     }
                  }

                  this.resetWindow();
                  break;
               case WRITE:
                  if (++this.tick >= 40) {
                     for (MixedServerLoad.Actor actor : this.actors) {
                        this.leave(actor);
                     }

                     this.listener.close();
                     this.report.put("disconnected_cleanly", server.getPlayerCount() == 0);
                     if (server.getPlayerCount() != 0) {
                        throw new IllegalStateException("Players left after teardown");
                     }

                     this.end(server, "passed");
                  }
            }
         } catch (Exception var11) {
            this.fail(server, var11);
         }
      }
   }

   private Map<String, Integer> checkFightTrios() {
      int admitted = 0;
      int tracked = 0;
      int delivered = 0;
      int withheld = 0;
      ArrayList<Map<Integer, Integer>> sinks = new ArrayList<>();

      for (MixedServerLoad.Actor actor : this.actors) {
         final ConcurrentHashMap<Integer, Integer> received = new ConcurrentHashMap<>();
         sinks.add(received);
         actor.link
            .channel()
            .pipeline()
            .addLast(
               "fight_trio_probe",
               new ChannelOutboundHandlerAdapter() {
                  {
                     Objects.requireNonNull(MixedServerLoad.this);
                  }

                  public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                     if (msg instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof CastStartPayload cast
                        && cast.moveId().equals("qa_fight_trio_probe")) {
                        received.merge(cast.entityId(), 1, Integer::sum);
                     }

                     super.write(ctx, msg, promise);
                  }
               }
            );
      }

      try {
         for (int slot = 0; slot < this.actors.size(); slot += 3) {
            MixedServerLoad.Actor owner = this.actors.get(slot);
            Set<ServerPlayer> trio = Set.of(owner.player, this.actors.get(slot + 1).player, this.actors.get(slot + 2).player);
            ServerPlayer outsider = this.actors.get((slot + 9) % this.actors.size()).player;
            Mob rival = owner.rival;
            Set<ServerPlayer> watchers = Set.copyOf(this.hage.getChunkSource().chunkMap.getPlayersWatching(rival));
            if (!Set.copyOf(Parties.members(owner.player)).equals(trio)
               || !watchers.equals(trio)
               || !Set.copyOf(FightGroups.participants(rival)).equals(trio)
               || FightGroups.canTrack(outsider, rival)) {
               throw new IllegalStateException(
                  "Fight roster mismatch for group "
                     + slot / 3
                     + " at "
                     + rival.position()
                     + ", native watchers "
                     + watchers.stream().map(Player::getPlainTextName).toList()
                     + ", members "
                     + trio.stream().map(p -> p.getPlainTextName() + " alive=" + p.isAlive() + " pos=" + p.blockPosition().toShortString()).toList()
               );
            }

            tracked += watchers.size();

            for (ServerPlayer member : trio) {
               if (FightGroups.inPrivateArena(member)) {
                  admitted++;
               }

               if (!FightGroups.canInteract(member, rival)) {
                  throw new IllegalStateException("Member lost own fight");
               }
            }

            Vec3 at = rival.position();
            CastStartPayload cast = new CastStartPayload(rival.getId(), "qa_fight_trio_probe", this.hage.getGameTime(), at, 0.0F, 0.0F, at, at.y, 20);

            for (ServerPlayer member : trio) {
               PacketDistributor.sendToPlayer(member, cast, new CustomPacketPayload[0]);
            }

            PacketDistributor.sendToPlayer(outsider, cast, new CustomPacketPayload[0]);
         }
      } finally {
         for (MixedServerLoad.Actor actor : this.actors) {
            Channel channel = actor.link.channel();
            channel.eventLoop().submit(() -> channel.pipeline().remove("fight_trio_probe")).syncUninterruptibly();
         }
      }

      for (int slot = 0; slot < this.actors.size(); slot += 3) {
         int source = this.actors.get(slot).rival.getId();

         for (int member = slot; member < slot + 3; member++) {
            if (!sinks.get(member).equals(Map.of(source, 1))) {
               throw new IllegalStateException("Wrong native cast recipients for " + member);
            }

            delivered++;
         }

         if (!sinks.get((slot + 9) % this.actors.size()).containsKey(source)) {
            withheld++;
         }
      }

      if (tracked == 300 && delivered == 300 && withheld == 100 && admitted == (this.bossTrios ? 300 : 0)) {
         return Map.of(
            "groups",
            100,
            "members",
            300,
            "trackedPrivateNpcPairs",
            tracked,
            "privateCastsDelivered",
            delivered,
            "outsiderCastsWithheld",
            withheld,
            "admitted",
            admitted
         );
      } else {
         throw new IllegalStateException("Invalid trio tracker/recipient/admission totals: " + List.<Integer>of(tracked, delivered, withheld, admitted));
      }
   }

   private static void command(MinecraftServer server, String verb) throws Exception {
      int ok = server.getCommands().getDispatcher().execute("clover perf " + verb, server.createCommandSourceStack());
      if (ok != 1) {
         throw new IllegalStateException("Performance command " + verb + " returned " + ok);
      }
   }

   private long bytes() {
      long total = this.closedBytes;

      for (MixedServerLoad.Actor a : this.actors) {
         total += a.link.receivedBytes();
      }

      return total;
   }

   private void resetWindow() {
      this.tick = 0;
      this.actions = new MixedServerLoad.Counters();
      this.bytesAtStart = this.bytes();
      CloverAutoDoors.resetCost();
   }

   private void finishWindow() {
      if (this.hage.getServer().getPlayerCount() != this.actors.size()) {
         throw new IllegalStateException("Online count drift");
      } else {
         long[] sorted = (long[])this.times.clone();
         Arrays.sort(sorted);
         Map<String, Object> row = new LinkedHashMap<>();
         row.put("online", this.actors.size());
         row.put("logging", this.phase == MixedServerLoad.Phase.ON);
         row.put("round", this.phase == MixedServerLoad.Phase.OFF ? 0 : this.round + 1);
         row.put("ticks", sorted.length);
         row.put("avgMs", Arrays.stream(sorted).average().orElseThrow() / 1000000.0);
         row.put("p95Ms", sorted[(int)Math.ceil(sorted.length * 0.95) - 1] / 1000000.0);
         row.put("p99Ms", sorted[(int)Math.ceil(sorted.length * 0.99) - 1] / 1000000.0);
         row.put("maxMs", sorted[sorted.length - 1] / 1000000.0);
         row.put("over50", Arrays.stream(sorted).filter(n -> n > 50000000L).count());
         row.put("outboundTcpBytesReceived", this.bytes() - this.bytesAtStart);
         row.put("doorMeasurement", CloverAutoDoors.costReport());
         row.put("actions", this.actions);
         this.windows.add(row);
         this.cohortHarvests = this.cohortHarvests + this.actions.harvested;
         this.cohortReplies = this.cohortReplies + this.actions.npcReplies;
         row.put("charactersWithStartedStory", this.storyStarts);
         BlockClover.LOGGER.info("Dedicated load window {}", row);
         if (this.actions.moved == 0
            || this.actions.landed == 0
            || this.actions.journals == 0
            || this.actions.logins != this.actions.logouts
            || WINDOW >= 100 && this.actions.logins == 0) {
            throw new IllegalStateException("Mixed workload did not exercise required actions");
         }
      }
   }

   private void releasePreloadTickets() {
      for (ChunkPos chunk : this.preloadTickets) {
         this.hage.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, chunk, 3);
      }

      this.preloadTickets.clear();
   }

   private void fail(MinecraftServer server, Exception error) {
      if (this.fightProfile != null) {
         this.fightProfile.close();
      }

      this.releasePreloadTickets();
      BlockClover.LOGGER.error("Dedicated load workload failed", error);
      this.report.put("error", error.toString());

      for (MixedServerLoad.Actor a : this.actors) {
         try {
            if (server.getPlayerList().getPlayer(a.player.getUUID()) == a.player) {
               this.leave(a);
            }
         } catch (Exception var7) {
            BlockClover.LOGGER.warn("Load QA disconnect", var7);
         }
      }

      try {
         if (this.listener != null) {
            this.listener.close();
         }
      } catch (Exception var6) {
         BlockClover.LOGGER.warn("Load QA listener cleanup", var6);
      }

      this.end(server, "failed");
   }

   private void end(MinecraftServer server, String status) {
      this.phase = MixedServerLoad.Phase.DONE;
      this.report.put("status", status);
      this.report.put("dedicated", server.isDedicatedServer());
      this.report.put("hostCpu", System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "unknown"));
      this.report.put("hostProcessors", Runtime.getRuntime().availableProcessors());
      this.report.put("simulationDistance", server.getPlayerList().getSimulationDistance());
      this.report.put("viewDistance", server.getPlayerList().getViewDistance());
      this.report.put("warmupTicks", WARM);
      this.report.put("windows", this.windows);

      try {
         Path output = Path.of(System.getProperty("blockclover.serverAuditOutput"));
         Files.createDirectories(output.getParent());
         Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
      } catch (Exception var4) {
         BlockClover.LOGGER.error("Load report could not be saved", var4);
      }

      server.halt(false);
   }

   private static final class Actor {
      final int index;
      final FarmSites.Row row;
      final Vec3 home;
      ServerPlayer player;
      LoadClientConnection link;
      Mob rival;
      int harvests;

      Actor(int index, List<List<Vec3>> lanes) {
         this.index = index;
         int group = index / 3;
         int site = (MixedServerLoad.FIGHT_TRIOS ? group : index) % MixedServerLoad.SITES.size();
         this.row = Objects.requireNonNull(FarmSites.row(MixedServerLoad.SITES.get(site), "tato"));
         Vec3 field = this.row.work().get(1);
         int berth = (MixedServerLoad.FIGHT_TRIOS ? group : index) / MixedServerLoad.SITES.size();
         Vec3 farm = field.add((berth % 3 - 1) * 0.12, 0.08, -2.45);
         List<Vec3> choices = lanes.get(site);
         if (MixedServerLoad.FIGHT_TRIOS && group % 4 == 0) {
            List<Vec3> nearFarm = choices.stream().filter(at -> at.distanceToSqr(farm) <= 256.0).toList();
            if (nearFarm.isEmpty()) {
               throw new IllegalStateException("No tested farm-side standing pad within 16 blocks of " + farm);
            }

            choices = nearFarm;
         }

         Vec3 lane = choices.get(berth % choices.size());
         this.home = this.farmer() ? farm : lane;
      }

      boolean farmer() {
         return MixedServerLoad.FIGHT_TRIOS ? this.index % 3 == 1 && this.index / 3 % 4 == 0 : this.index % 8 == 0;
      }

      boolean fighter() {
         return MixedServerLoad.FIGHT_TRIOS ? this.index % 3 == 0 : this.index % 8 == 1;
      }
   }

   private static final class Counters {
      int moved;
      int landed;
      int farmStarted;
      int harvested;
      int journals;
      int journalChanges;
      int npcReplies;
      int logins;
      int logouts;
   }

   private static enum Phase {
      SETUP,
      WARMUP,
      OFF,
      ON,
      WRITE,
      DONE;
   }
}
