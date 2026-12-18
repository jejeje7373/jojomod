package com.blockclover.party;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.encounter.FightGroups;
import com.blockclover.network.PlayerPortraitPayloads;
import com.blockclover.performance.LocatorOptimization;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.trade.TradeService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class PartyService {
   static final long LEAD_GRACE_MS = 60000L;
   private static final double BUCKET = 10.0;
   private static final double REFILL_PER_MS = 0.004;
   private static final long ROSTER_MS = 1000L;
   @Nullable
   private static PartyService.Save save;
   private static final Map<UUID, double[]> buckets = new HashMap<>();
   private static final Map<UUID, Long> rosterAt = new HashMap<>();
   private static final PartyPresence presence = new PartyPresence();
   private static final Map<UUID, Integer> framesSent = new HashMap<>();
   private static int tick;
   @Nullable
   private static UUID leaving;

   private PartyService() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(PartyService::started);
      NeoForge.EVENT_BUS.addListener(e -> stopped());
      NeoForge.EVENT_BUS.addListener(PartyService::loggedIn);
      NeoForge.EVENT_BUS.addListener(PartyService::loggedOut);
      NeoForge.EVENT_BUS.addListener(PartyService::tick);
      NeoForge.EVENT_BUS.addListener(PartyService::incomingDamage);
      NeoForge.EVENT_BUS.addListener(PartyService::effectApplicable);
   }

   private static void started(ServerStartedEvent e) {
      MinecraftServer server = e.getServer();
      PartyService.Save s = (PartyService.Save)server.overworld().getDataStorage().computeIfAbsent(PartyService.Save.TYPE);
      PartyBook book = new PartyBook(Parties.configuredSize());

      for (PartyBook.Party p : s.parties) {
         book.restore(p);
      }

      s.blocks.forEach((by, who) -> book.restoreBlocks(by, new HashSet<>(who)));
      save = s;
      Parties.open(server, book);
      long now = System.currentTimeMillis();

      for (PartyBook.Party p : book.parties()) {
         presence.restoreLeader(p.leader(), now);
      }
   }

   private static void stopped() {
      Parties.close();
      save = null;
      buckets.clear();
      rosterAt.clear();
      presence.clear();
      framesSent.clear();
   }

   private static void loggedIn(PlayerLoggedInEvent e) {
      PartyBook book = Parties.book();
      if (e.getEntity() instanceof ServerPlayer p && book != null) {
         if (save != null && !p.getGameProfile().name().equals(save.names.get(p.getUUID()))) {
            save.names.put(p.getUUID(), p.getGameProfile().name());
            save.setDirty();
         }

         rememberPortrait(p.getUUID(), PlayerPortraitKey.of(p));
         book.partyOf(p.getUUID()).ifPresent(party -> framesSent.remove(party.id()));
         syncAround(p.getUUID());
      }
   }

   private static void loggedOut(PlayerLoggedOutEvent e) {
      PartyBook book = Parties.book();
      if (e.getEntity() instanceof ServerPlayer p && book != null) {
         UUID id = p.getUUID();
         rememberPortrait(id, PlayerPortraitKey.of(p));
         long now = System.currentTimeMillis();
         Set<UUID> touched = new LinkedHashSet<>();
         List<PartyBook.Invite> open = book.invites();
         book.dropInvites(id);
         answered(open, book, touched);
         presence.leave(book, id, now);
         buckets.remove(id);
         rosterAt.remove(id);
         book.partyOf(id).ifPresent(party -> touched.addAll(party.members()));
         touched.remove(id);
         leaving = id;
         sync(touched);
         leaving = null;
      }
   }

   private static void tick(Post e) {
      PartyBook book = Parties.book();
      if (book != null) {
         tick++;
         if (tick % 10 == 0) {
            Map<UUID, PartyBook.Party> online = presence.onlineParties(book);
            if (tick % 20 == 0) {
               long now = System.currentTimeMillis();
               int wasSize = book.size();
               book.setSize(Parties.configuredSize());
               Set<UUID> touched = new LinkedHashSet<>();
               if (book.size() != wasSize) {
                  for (ServerPlayer sp : e.getServer().getPlayerList().getPlayers()) {
                     touched.add(sp.getUUID());
                  }
               }

               for (PartyBook.Invite gone : book.prune(now)) {
                  touched.add(gone.from());
                  if (!gone.hidden()) {
                     touched.add(gone.to());
                  }
               }

               MinecraftServer server = e.getServer();
               List<PartyBook.Invite> open = book.invites();

               for (PartyBook.Party p : online.values()) {
                  Long away = presence.awaySince(p.leader());
                  if (away != null && now - away >= 60000L && book.passLead(p.id(), u -> server.getPlayerList().getPlayer(u) != null)) {
                     touched.addAll(p.members());
                     changed();
                  }
               }

               answered(open, book, touched);
               sync(touched);
            }

            frames(e.getServer(), online);
         }
      }
   }

   public static void handle(PartyPayloads.ActionPayload msg, IPayloadContext ctx) {
      if (ctx.player() instanceof ServerPlayer p && Parties.book() != null) {
         if (msg.action() >= 0 && msg.action() < PartyPayloads.Action.values().length && spend(p.getUUID())) {
            PartyPayloads.Action a = PartyPayloads.Action.values()[msg.action()];
            if (a == PartyPayloads.Action.ROSTER) {
               roster(p);
            } else {
               apply(p, a, msg.target());
            }
         }
      }
   }

   static void apply(ServerPlayer p, PartyPayloads.Action a, UUID target) {
      PartyBook book = Parties.book();
      MinecraftServer server = p.level().getServer();
      if (book != null && server != null) {
         UUID me = p.getUUID();
         long now = System.currentTimeMillis();
         ServerPlayer other = server.getPlayerList().getPlayer(target);
         Set<UUID> touched = new LinkedHashSet<>();
         touched.add(me);
         touched.add(target);
         book.partyOf(me).ifPresent(x -> touched.addAll(x.members()));
         book.partyOf(target).ifPresent(x -> touched.addAll(x.members()));
         List<PartyBook.Invite> open = book.invites();
         PartyBook.Result var10000;
         if (!free(p)) {
            var10000 = PartyBook.Result.NOT_NOW;
         } else {
            switch (a) {
               case INVITE:
                  var10000 = other != null && !other.isSpectator() ? book.invite(me, target, now) : PartyBook.Result.NOT_ONLINE;
                  break;
               case CANCEL:
                  var10000 = book.cancel(me, target);
                  break;
               case ACCEPT:
                  var10000 = book.accept(me, target, now);
                  break;
               case DECLINE:
                  var10000 = book.decline(me, target, now);
                  break;
               case LEAVE:
                  var10000 = book.leave(me, now);
                  break;
               case KICK:
                  var10000 = book.kick(me, target, now);
                  break;
               case PROMOTE:
                  var10000 = book.promote(me, target);
                  break;
               case DISBAND:
                  var10000 = book.disband(me, now);
                  break;
               case BLOCK:
                  var10000 = other == null && !book.together(me, target) ? PartyBook.Result.NOT_ONLINE : book.block(me, target);
                  break;
               case UNBLOCK:
                  var10000 = book.unblock(me, target);
                  break;
               case ROSTER:
                  var10000 = PartyBook.Result.OK;
                  break;
               default:
                  throw new MatchException(null, null);
            }
         }

         PartyBook.Result r = var10000;
         if (r != PartyBook.Result.OK) {
            notice(p, "blocked", "blockclover.party.result." + r.name().toLowerCase(Locale.ROOT), null);
            sync(Set.of(me));
         } else {
            book.partyOf(me).ifPresent(x -> touched.addAll(x.members()));
            Set<UUID> regrouped = Set.copyOf(touched);
            answered(open, book, touched);
            if (a != PartyPayloads.Action.INVITE && a != PartyPayloads.Action.CANCEL && a != PartyPayloads.Action.DECLINE) {
               changed();
            }

            if (a == PartyPayloads.Action.ACCEPT || a == PartyPayloads.Action.LEAVE || a == PartyPayloads.Action.KICK || a == PartyPayloads.Action.DISBAND) {
               List<ServerPlayer> affected = regrouped.stream().<ServerPlayer>map(server.getPlayerList()::getPlayer).filter(Objects::nonNull).toList();
               FightGroups.partyChanged(affected);
               LocatorOptimization.partyChanged(affected);
            }

            if (a == PartyPayloads.Action.BLOCK) {
               TradeService.blocked(server, me, target);
            }

            String myName = p.getGameProfile().name();
            String theirName = other != null ? other.getGameProfile().name() : name(target);
            switch (a) {
               case INVITE:
                  notice(p, "party", "blockclover.party.toast.invited", theirName);
               case CANCEL:
               default:
                  break;
               case ACCEPT:
                  for (UUID m : book.partyOf(me).map(PartyBook.Party::members).orElse(List.of())) {
                     ServerPlayer mp = server.getPlayerList().getPlayer(m);
                     if (mp != null) {
                        notice(
                           mp,
                           "party",
                           m.equals(me) ? "blockclover.party.toast.you_joined" : "blockclover.party.toast.joined",
                           m.equals(me) ? theirName : myName
                        );
                     }
                  }
                  break;
               case DECLINE:
                  if (other != null) {
                     notice(other, "party", "blockclover.party.toast.declined", myName);
                  }
                  break;
               case LEAVE:
                  notifyAll(server, regrouped, me, "blockclover.party.toast.left", myName);
                  break;
               case KICK:
                  if (other != null) {
                     notice(other, "party", "blockclover.party.toast.kicked_you", myName);
                  }

                  notifyAll(server, regrouped, target, "blockclover.party.toast.kicked", theirName);
                  break;
               case PROMOTE:
                  notifyAll(server, regrouped, null, "blockclover.party.toast.leader", theirName);
                  break;
               case DISBAND:
                  notifyAll(server, regrouped, null, "blockclover.party.toast.disbanded", myName);
            }

            sync(touched);
         }
      }
   }

   private static boolean free(ServerPlayer p) {
      return p.isAlive() && !p.isRemoved() && !p.isSpectator() && !CloverTaskLock.sceneActive(p);
   }

   private static void answered(List<PartyBook.Invite> before, PartyBook book, Set<UUID> touched) {
      List<PartyBook.Invite> after = book.invites();

      for (PartyBook.Invite i : before) {
         if (!after.contains(i)) {
            touched.add(i.from());
            touched.add(i.to());
         }
      }
   }

   private static boolean spend(UUID id) {
      long now = System.currentTimeMillis();
      double[] b = buckets.computeIfAbsent(id, k -> new double[]{10.0, now});
      b[0] = Math.min(10.0, b[0] + (now - b[1]) * 0.004);
      b[1] = now;
      if (b[0] < 1.0) {
         return false;
      } else {
         b[0]--;
         return true;
      }
   }

   private static void roster(ServerPlayer p) {
      long now = System.currentTimeMillis();
      Long last = rosterAt.get(p.getUUID());
      if (last == null || now - last >= 1000L) {
         rosterAt.put(p.getUUID(), now);
         PartyBook book = Parties.book();
         MinecraftServer server = p.level().getServer();
         if (book != null && server != null) {
            List<PartyPayloads.RosterRow> rows = new ArrayList<>();

            for (ServerPlayer o : server.getPlayerList().getPlayers()) {
               if (o != p && !o.isSpectator() && rows.size() < 4096) {
                  int size = book.partyOf(o.getUUID()).map(x -> x.members().size()).orElse(0);
                  rows.add(new PartyPayloads.RosterRow(o.getUUID(), o.getGameProfile().name(), CloverStats.stats(o).level(), size));
               }
            }

            PacketDistributor.sendToPlayer(p, new PartyPayloads.RosterPayload(rows), new CustomPacketPayload[0]);
         }
      }
   }

   private static void changed() {
      PartyBook book = Parties.book();
      if (save != null && book != null) {
         save.capture(book);
      }
   }

   private static void syncAround(UUID id) {
      PartyBook book = Parties.book();
      if (book != null) {
         Set<UUID> touched = new LinkedHashSet<>();
         touched.add(id);
         book.partyOf(id).ifPresent(x -> touched.addAll(x.members()));
         long now = System.currentTimeMillis();
         book.incoming(id, now).forEach(i -> touched.add(i.from()));
         sync(touched);
      }
   }

   private static void sync(Set<UUID> ids) {
      MinecraftServer server = Parties.server();
      PartyBook book = Parties.book();
      if (server != null && book != null) {
         for (UUID id : ids) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            presence.sync(book, id, p != null);
            if (p != null) {
               sendOfflinePortraits(p, server, book);
               PacketDistributor.sendToPlayer(p, state(p.getUUID()), new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static void rememberPortrait(UUID id, PlayerPortraitKey key) {
      PartyService.Save s = save;
      if (s != null && key != null && key.isValid()) {
         Map<String, String> choices = PlayerPortraitKey.unpack(key).choices();
         if (!choices.equals(s.portraitLooks.get(id))) {
            s.portraitLooks.put(id, Map.copyOf(choices));
            s.setDirty();
         }
      }
   }

   private static void sendOfflinePortraits(ServerPlayer recipient, MinecraftServer server, PartyBook book) {
      PartyService.Save s = save;
      if (s != null && !s.portraitLooks.isEmpty()) {
         Set<UUID> offline = new LinkedHashSet<>();
         book.partyOf(recipient.getUUID()).ifPresent(party -> {
            for (UUID m : party.members()) {
               if (!online(m)) {
                  offline.add(m);
               }
            }
         });

         for (UUID b : book.blockedBy(recipient.getUUID())) {
            if (!online(b)) {
               offline.add(b);
            }
         }

         for (UUID id : offline) {
            PlayerPortraitKey key = savedPortrait(s, id);
            if (key != null) {
               PacketDistributor.sendToPlayer(recipient, new PlayerPortraitPayloads.Update(id, key), new CustomPacketPayload[0]);
            }
         }
      }
   }

   @Nullable
   private static PlayerPortraitKey savedPortrait(PartyService.Save s, UUID id) {
      Map<String, String> choices = s.portraitLooks.get(id);
      if (choices != null && !choices.isEmpty()) {
         PlayerPortraitKey key = PlayerPortraitKey.pack(CloverAppearance.of(1, choices));
         return key.isValid() ? key : null;
      } else {
         return null;
      }
   }

   static PartyPayloads.StatePayload state(UUID id) {
      PartyBook book = Parties.book();
      long now = System.currentTimeMillis();
      if (book == null) {
         return new PartyPayloads.StatePayload(UUIDUtil.uuidFromIntArray(new int[4]), List.of(), List.of(), List.of(), 4);
      } else {
         Optional<PartyBook.Party> party = book.partyOf(id);
         List<PartyPayloads.Member> members = party.<List<PartyPayloads.Member>>map(
               x -> x.members().stream().map(m -> new PartyPayloads.Member(m, name(m), online(m))).toList()
            )
            .orElse(List.of());
         List<PartyPayloads.InviteView> invites = new ArrayList<>();

         for (PartyBook.Invite i : book.incoming(id, now)) {
            invites.add(new PartyPayloads.InviteView(i.from(), name(i.from()), true, secs(i, now)));
         }

         for (PartyBook.Invite i : book.outgoing(id, now)) {
            invites.add(new PartyPayloads.InviteView(i.to(), name(i.to()), false, secs(i, now)));
         }

         List<PartyPayloads.Member> blocked = book.blockedBy(id).stream().map(b -> new PartyPayloads.Member(b, name(b), online(b))).toList();
         UUID leader = party.map(PartyBook.Party::leader).orElse(UUIDUtil.uuidFromIntArray(new int[4]));
         return new PartyPayloads.StatePayload(leader, members, invites.stream().limit(64L).toList(), blocked, book.size());
      }
   }

   private static int secs(PartyBook.Invite i, long now) {
      return (int)Math.max(0L, (i.expires() - now + 999L) / 1000L);
   }

   private static boolean online(UUID id) {
      MinecraftServer server = Parties.server();
      return server != null && !id.equals(leaving) && server.getPlayerList().getPlayer(id) != null;
   }

   private static String name(UUID id) {
      MinecraftServer server = Parties.server();
      ServerPlayer p = server == null ? null : server.getPlayerList().getPlayer(id);
      if (p != null) {
         return p.getGameProfile().name();
      } else {
         String n = save == null ? null : save.names.get(id);
         return n == null ? "?" : (n.length() > 16 ? n.substring(0, 16) : n);
      }
   }

   private static void frames(MinecraftServer server, Map<UUID, PartyBook.Party> active) {
      framesSent.keySet().retainAll(active.keySet());

      for (PartyBook.Party party : active.values()) {
         List<ServerPlayer> online = new ArrayList<>();
         List<PartyPayloads.Frame> frames = new ArrayList<>();

         for (UUID m : party.members()) {
            ServerPlayer p = server.getPlayerList().getPlayer(m);
            if (p == null) {
               frames.add(new PartyPayloads.Frame(m, 0.0F, 0.0F, 0.0F, 0.0F, 0, 2));
            } else {
               online.add(p);
               frames.add(
                  new PartyPayloads.Frame(
                     m,
                     round(p.getHealth()),
                     round(p.getMaxHealth()),
                     round((float)CloverMana.of(p).current()),
                     round((float)CloverMana.max(p)),
                     CloverStats.stats(p).level(),
                     p.isDeadOrDying() ? 1 : 0
                  )
               );
            }
         }

         if (online.size() < 2) {
            framesSent.remove(party.id());
         } else {
            int hash = frames.hashCode();
            Integer was = framesSent.put(party.id(), hash);
            if (was == null || was != hash) {
               PartyPayloads.FramesPayload payload = new PartyPayloads.FramesPayload(frames);

               for (ServerPlayer p : online) {
                  PacketDistributor.sendToPlayer(p, payload, new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   private static float round(float v) {
      return Math.round(v * 2.0F) / 2.0F;
   }

   private static void notice(ServerPlayer p, String kind, String key, @Nullable String name) {
      PacketDistributor.sendToPlayer(
         p, new QuestNoticesPayload(List.of(new QuestState.Notice(kind, key, null, null, null, name, 0L, 0))), new CustomPacketPayload[0]
      );
   }

   private static void notifyAll(MinecraftServer server, Set<UUID> ids, @Nullable UUID skip, String key, String name) {
      for (UUID id : ids) {
         if (!id.equals(skip)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
               notice(p, "party", key, name);
            }
         }
      }
   }

   private static void incomingDamage(LivingIncomingDamageEvent e) {
      LivingEntity victim = e.getEntity();
      if (!victim.level().isClientSide()) {
         DamageSource src = e.getSource();
         Entity by = src.getEntity() != null ? src.getEntity() : src.getDirectEntity();
         if (by != null && by != victim && teammates(by, victim)) {
            e.setCanceled(true);
         } else if (!e.isCanceled() && e.getAmount() > 0.0F && Parties.book() != null) {
            UUID attacker = Parties.playerOf(by);
            UUID target = Parties.playerOf(victim);
            if (attacker != null && target != null && !attacker.equals(target)) {
               Parties.book().fought(attacker, target, System.currentTimeMillis());
            }
         }
      }
   }

   private static boolean teammates(Entity by, Entity victim) {
      UUID a = Parties.playerOf(by);
      UUID b = Parties.playerOf(victim);
      return a != null && b != null && !a.equals(b) && !Parties.canHarm(by, victim);
   }

   private static void effectApplicable(Applicable e) {
      Entity source = e.getEffectSource();
      if (source != null && source != e.getEntity()) {
         if (((MobEffect)e.getEffectInstance().getEffect().value()).getCategory() == MobEffectCategory.HARMFUL) {
            if (teammates(source, e.getEntity())) {
               e.setResult(Result.DO_NOT_APPLY);
            } else if (!e.getEntity().level().isClientSide() && e.getResult() != Result.DO_NOT_APPLY && Parties.book() != null) {
               UUID attacker = Parties.playerOf(source);
               UUID target = Parties.playerOf(e.getEntity());
               if (attacker != null && target != null && !attacker.equals(target)) {
                  Parties.book().fought(attacker, target, System.currentTimeMillis());
               }
            }
         }
      }
   }

   static final class Save extends SavedData {
      private static final Codec<PartyBook.Party> PARTY = RecordCodecBuilder.create(
         i -> i.group(
               UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(PartyBook.Party::id),
               UUIDUtil.STRING_CODEC.fieldOf("leader").forGetter(PartyBook.Party::leader),
               UUIDUtil.STRING_CODEC.listOf().fieldOf("members").forGetter(PartyBook.Party::members)
            )
            .apply(i, PartyBook.Party::new)
      );
      static final Codec<PartyService.Save> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               PARTY.listOf().optionalFieldOf("parties", List.of()).forGetter(s -> s.parties),
               Codec.unboundedMap(UUIDUtil.STRING_CODEC, UUIDUtil.STRING_CODEC.listOf()).optionalFieldOf("blocks", Map.of()).forGetter(s -> s.blocks),
               Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).optionalFieldOf("names", Map.of()).forGetter(s -> s.names),
               Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(Codec.STRING, Codec.STRING))
                  .optionalFieldOf("portrait_looks", Map.of())
                  .forGetter(s -> s.portraitLooks)
            )
            .apply(i, PartyService.Save::new)
      );
      static final SavedDataType<PartyService.Save> TYPE = new SavedDataType(BlockClover.id("parties"), PartyService.Save::new, CODEC);
      private List<PartyBook.Party> parties;
      private Map<UUID, List<UUID>> blocks;
      private final Map<UUID, String> names;
      private final Map<UUID, Map<String, String>> portraitLooks;

      Save() {
         this(List.of(), Map.of(), Map.of(), Map.of());
      }

      Save(List<PartyBook.Party> parties, Map<UUID, List<UUID>> blocks, Map<UUID, String> names, Map<UUID, Map<String, String>> portraitLooks) {
         this.parties = List.copyOf(parties);
         this.blocks = Map.copyOf(blocks);
         this.names = new HashMap<>(names);
         this.portraitLooks = new HashMap<>(portraitLooks);
      }

      void capture(PartyBook book) {
         this.parties = book.parties();
         Map<UUID, List<UUID>> b = new HashMap<>();
         book.blocks().forEach((k, v) -> b.put(k, List.copyOf(v)));
         this.blocks = Map.copyOf(b);
         this.setDirty();
      }
   }
}
