package com.blockclover.client.party;

import com.blockclover.client.ui.paint.PartyPage;
import com.blockclover.party.Parties;
import com.blockclover.party.PartyPayloads;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientParties {
   private static final UUID NONE = new UUID(0L, 0L);
   private static volatile List<UUID> members = List.of();
   private static volatile List<PartyPayloads.Member> named = List.of();
   private static volatile UUID leader = NONE;
   private static volatile List<PartyPayloads.InviteView> invites = List.of();
   private static volatile long invitesAt;
   private static volatile List<PartyPayloads.Member> blocked = List.of();
   private static volatile int size = 4;
   private static volatile List<PartyPayloads.RosterRow> roster = List.of();
   private static volatile long rosterAt;
   private static volatile Map<UUID, PartyPayloads.Frame> frames = Map.of();

   private ClientParties() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.register(PartyPayloads.StatePayload.TYPE, (p, ctx) -> state(p));
         e.register(PartyPayloads.RosterPayload.TYPE, (p, ctx) -> {
            roster = List.copyOf(p.rows());
            rosterAt = Util.getMillis();
         });
         e.register(PartyPayloads.FramesPayload.TYPE, (p, ctx) -> frames(p.frames()));
      });
      NeoForge.EVENT_BUS.addListener(e -> clear());
      PartyInviteCard.register(modBus);
      MinimapBounds.register();
   }

   public static List<UUID> members() {
      return members;
   }

   public static boolean isMember(UUID id) {
      return members.contains(id);
   }

   public static List<PartyPayloads.Member> named() {
      return named;
   }

   public static boolean inParty() {
      return !members.isEmpty();
   }

   public static boolean isLeader(UUID id) {
      return id.equals(leader);
   }

   @Nullable
   public static UUID leader() {
      return NONE.equals(leader) ? null : leader;
   }

   public static List<PartyPayloads.InviteView> invites() {
      int gone = (int)((Util.getMillis() - invitesAt) / 1000L);
      return invites.stream()
         .map(i -> new PartyPayloads.InviteView(i.id(), i.name(), i.incoming(), Math.max(0, i.secondsLeft() - gone)))
         .filter(i -> i.secondsLeft() > 0)
         .toList();
   }

   static List<PartyPage.Invite> openInvites() {
      if (invites.isEmpty()) {
         return List.of();
      } else {
         double gone = inviteClock();
         boolean party = inParty();
         return invites.stream()
            .map(i -> new PartyPage.Invite(i.id().toString(), i.name(), i.incoming(), i.secondsLeft() - gone))
            .filter(i -> i.left() > 0.0 && (!i.incoming() || !party))
            .toList();
      }
   }

   public static double inviteClock() {
      return (Util.getMillis() - invitesAt) / 1000.0;
   }

   public static List<PartyPayloads.Member> blocked() {
      return blocked;
   }

   public static boolean isBlocked(UUID id) {
      return blocked.stream().anyMatch(m -> m.id().equals(id));
   }

   public static int size() {
      return size;
   }

   public static List<PartyPayloads.RosterRow> roster() {
      return roster;
   }

   @Nullable
   public static PartyPayloads.Frame frame(UUID id) {
      return frames.get(id);
   }

   public static void send(PartyPayloads.Action a, UUID target) {
      if (Minecraft.getInstance().getConnection() != null) {
         ClientPacketDistributor.sendToServer(PartyPayloads.ActionPayload.of(a, target), new CustomPacketPayload[0]);
      }
   }

   public static void refreshRoster() {
      if (Util.getMillis() - rosterAt > 2000L) {
         rosterAt = Util.getMillis();
         send(PartyPayloads.Action.ROSTER, NONE);
      }
   }

   private static void state(PartyPayloads.StatePayload p) {
      named = List.copyOf(p.members());
      members = p.members().stream().map(PartyPayloads.Member::id).toList();
      leader = p.leader();
      invites = List.copyOf(p.invites());
      invitesAt = Util.getMillis();
      blocked = List.copyOf(p.blocked());
      size = p.size();
      if (members.isEmpty()) {
         frames = Map.of();
      }
   }

   private static void frames(List<PartyPayloads.Frame> list) {
      Map<UUID, PartyPayloads.Frame> m = new HashMap<>();

      for (PartyPayloads.Frame f : list) {
         PartyPayloads.Frame was = frames.get(f.id());
         m.put(
            f.id(),
            f.level() <= 0 && was != null ? new PartyPayloads.Frame(f.id(), f.health(), f.maxHealth(), f.mana(), f.maxMana(), was.level(), f.flags()) : f
         );
      }

      frames = Map.copyOf(m);
   }

   public static void stage(PartyPayloads.StatePayload state, List<PartyPayloads.RosterRow> rows, List<PartyPayloads.Frame> list) {
      state(state);
      roster = List.copyOf(rows);
      rosterAt = Long.MAX_VALUE;
      frames(list);
   }

   public static void clear() {
      members = List.of();
      named = List.of();
      leader = NONE;
      invites = List.of();
      blocked = List.of();
      roster = List.of();
      rosterAt = 0L;
      frames = Map.of();
      PartyFaces.clear();
      PartyFrames.clear();
      PartyInviteCard.clear();
   }

   public static void init() {
   }

   static {
      Parties.clientView = (a, b) -> isMember(a) && isMember(b);
   }
}
