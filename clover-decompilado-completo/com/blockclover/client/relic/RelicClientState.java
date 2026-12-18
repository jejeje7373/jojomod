package com.blockclover.client.relic;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.ui.relic.RelicChoicePaint;
import com.blockclover.client.ui.relic.RelicChoiceScreens;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;
import com.blockclover.relic.TomeDef;
import com.blockclover.relic.net.RelicCastStatePayload;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.net.RelicPartyPayload;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.relic.net.RelicRefusalPayload;
import com.blockclover.relic.net.RelicStatePayload;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RelicClientState {
   private static volatile RelicState state = RelicState.EMPTY;
   private static volatile long serverTick;
   private static volatile long serverEpochMs;
   private static volatile long receivedAtMs;
   private static volatile Map<String, RelicPickOfferPayload> offers = Map.of();
   @Nullable
   private static volatile RelicClientState.Casting casting;
   @Nullable
   private static volatile RelicClientState.Refusal lastRefusal;
   private static volatile Map<String, RelicClientState.Refusal> refusalsByKind = Map.of();
   private static volatile Map<String, RelicClientState.Refusal> gateRefusals = Map.of();
   private static volatile Map<String, List<RelicChoiceRules.Member>> gatePartyByPlace = Map.of();
   @Nullable
   private static volatile List<RelicChoicePaint.PartyMark> choiceParty;
   private static final AtomicLong PARTY_REVISION = new AtomicLong();

   private RelicClientState() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.register(RelicStatePayload.TYPE, (p, ctx) -> receive(p));
         e.register(RelicPickOfferPayload.TYPE, (p, ctx) -> offer(p));
         e.register(RelicCastStatePayload.TYPE, (p, ctx) -> receiveCastState(p));
         e.register(RelicPartyPayload.TYPE, (p, ctx) -> receiveParty(p));
         e.register(RelicRefusalPayload.TYPE, (p, ctx) -> receiveRefusal(p));
      });
      NeoForge.EVENT_BUS.addListener(e -> clear());
      RelicChoiceScreens.enter = placeId -> {
         if (Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(RelicEnterPayload.enter(placeId), new CustomPacketPayload[0]);
         }
      };
      RelicChoiceScreens.gateParty = RelicClientState::gateParty;
      RelicChoiceScreens.gateRefusal = RelicClientState::gateRefusal;
      RelicChoiceScreens.party = RelicClientState::choiceParty;
      RelicChoiceScreens.register();
      registerClientHook("ClientSteelBulwark", modBus);
      registerClientHook("ClientTomeConfinement", modBus);
      registerClientHook("ClientTomeBinding", modBus);
      registerClientHook("ClientTomeReversal", modBus);
      registerClientHook("ClientMirrorMasquerade", modBus);
      registerClientHook("ClientGreatTree", modBus);
      registerClientHook("ClientCrimsonBloodthorn", modBus);
   }

   private static void registerClientHook(String simpleName, IEventBus modBus) {
      try {
         Class.forName("com.blockclover.client.relic." + simpleName).getMethod("register", IEventBus.class).invoke(null, modBus);
      } catch (ClassNotFoundException var3) {
      } catch (ReflectiveOperationException var4) {
         throw new IllegalStateException("Failed to register relic client hook " + simpleName, var4);
      }
   }

   private static void receive(RelicStatePayload p) {
      state = p.state();
      serverTick = p.gameTime();
      serverEpochMs = p.epochMs();
      receivedAtMs = Util.getMillis();
      LinkedHashMap<String, RelicPickOfferPayload> kept = new LinkedHashMap<>();
      offers.forEach((id, offer) -> {
         if (state.pick(id).isPresent()) {
            kept.put(id, offer);
         }
      });
      offers = Map.copyOf(kept);
   }

   private static void offer(RelicPickOfferPayload p) {
      LinkedHashMap<String, RelicPickOfferPayload> next = new LinkedHashMap<>(offers);
      next.put(p.pickId(), p);
      offers = Map.copyOf(next);
      RelicChoiceScreens.offered(p);
   }

   private static void receiveCastState(RelicCastStatePayload p) {
      Slot slot = Slot.of(p.slot());
      casting = p.active() && slot != null && slot.relic() ? new RelicClientState.Casting(slot, p.relicId(), p.startTick(), p.endTick()) : null;
   }

   private static void receiveParty(RelicPartyPayload p) {
      String var1 = p.kind();
      switch (var1) {
         case "gate":
            List<RelicChoiceRules.Member> list = p.gateMembers()
               .stream()
               .map(
                  m -> new RelicChoiceRules.Member(
                     m.name(), m.book(), m.lockoutUntilMs() > 0L ? new RelicChoiceRules.Lock(m.lockoutUntilMs(), m.death()) : null, false
                  )
               )
               .toList();
            LinkedHashMap<String, List<RelicChoiceRules.Member>> next = new LinkedHashMap<>(gatePartyByPlace);
            next.put(p.placeId(), List.copyOf(list));
            gatePartyByPlace = Map.copyOf(next);
            PARTY_REVISION.incrementAndGet();
            break;
         case "choice":
            choiceParty = p.choiceMembers().stream().map(m -> new RelicChoicePaint.PartyMark(m.name(), m.chosen())).toList();
            PARTY_REVISION.incrementAndGet();
            break;
         case "choice_clear":
            choiceParty = null;
            PARTY_REVISION.incrementAndGet();
      }
   }

   private static void receiveRefusal(RelicRefusalPayload p) {
      if ("door".equals(p.kind()) && !p.scope().isEmpty()) {
         LinkedHashMap<String, RelicClientState.Refusal> next = new LinkedHashMap<>(gateRefusals);
         if (p.code().isEmpty() && p.langKey().isEmpty()) {
            next.remove(p.scope());
         } else {
            RelicClientState.Refusal r = new RelicClientState.Refusal(p.kind(), p.code(), p.langKey(), p.detail(), p.scope(), Util.getMillis());
            next.put(p.scope(), r);
            lastRefusal = r;
            LinkedHashMap<String, RelicClientState.Refusal> byKind = new LinkedHashMap<>(refusalsByKind);
            byKind.put(p.kind(), r);
            refusalsByKind = Map.copyOf(byKind);
         }

         gateRefusals = Map.copyOf(next);
         PARTY_REVISION.incrementAndGet();
      } else if (!p.code().isEmpty() || !p.langKey().isEmpty()) {
         RelicClientState.Refusal r = new RelicClientState.Refusal(p.kind(), p.code(), p.langKey(), p.detail(), p.scope(), Util.getMillis());
         lastRefusal = r;
         LinkedHashMap<String, RelicClientState.Refusal> next = new LinkedHashMap<>(refusalsByKind);
         next.put(p.kind(), r);
         refusalsByKind = Map.copyOf(next);
      }
   }

   private static void clear() {
      state = RelicState.EMPTY;
      offers = Map.of();
      receivedAtMs = 0L;
      casting = null;
      lastRefusal = null;
      refusalsByKind = Map.of();
      gateRefusals = Map.of();
      gatePartyByPlace = Map.of();
      choiceParty = null;
      PARTY_REVISION.incrementAndGet();
   }

   public static RelicState state() {
      return state;
   }

   public static String equippedTome() {
      return state.equippedTome();
   }

   public static Map<String, Integer> ownedTomes() {
      return state.ownedTomes();
   }

   public static int tier(String tome) {
      return state.ownedTomes().getOrDefault(tome, 0);
   }

   public static int maxTier(String tome) {
      TomeDef def = defs().tomes().get(tome);
      return def == null ? 0 : def.maxTier();
   }

   public static String equippedScroll() {
      return state.equippedScroll();
   }

   public static Set<String> seenScrolls() {
      return state.seenScrolls();
   }

   public static int scrollCount() {
      return scrollCount(state.equippedScroll());
   }

   public static int scrollCount(String scroll) {
      return state.count(scroll);
   }

   public static long cooldownLeft(Slot slot) {
      return state.cooldownLeft(slot, nowTick());
   }

   public static long cooldownTotal(Slot slot) {
      RelicDefs defs = defs();
      if (slot == Slot.SCROLL) {
         return defs.rules().scrollSlotCooldownTicks();
      } else {
         TomeDef def = defs.tomes().get(state.equippedTome());
         return slot == Slot.TOME && def != null ? def.cooldownTicks() : 0L;
      }
   }

   public static Map<String, RelicState.Lockout> lockouts() {
      LinkedHashMap<String, RelicState.Lockout> out = new LinkedHashMap<>();
      long now = nowEpochMs();
      state.lockouts().forEach((dungeon, lock) -> {
         if (lock.untilEpochMs() > now) {
            out.put(dungeon, lock);
         }
      });
      return out;
   }

   public static long lockoutLeftMs(String dungeon) {
      return state.lockedOut(dungeon, nowEpochMs()).map(l -> l.untilEpochMs() - nowEpochMs()).orElse(0L);
   }

   public static List<RelicPickOfferPayload> offers() {
      return List.copyOf(offers.values());
   }

   @Nullable
   public static RelicPickOfferPayload offer(String pickId) {
      return offers.get(pickId);
   }

   public static long nowTick() {
      return serverTick + (Util.getMillis() - receivedAtMs) / 50L;
   }

   public static long nowEpochMs() {
      return serverEpochMs + (Util.getMillis() - receivedAtMs);
   }

   @Nullable
   public static RelicClientState.Casting casting() {
      RelicClientState.Casting c = casting;
      if (c == null) {
         return null;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && level.getGameTime() >= c.endTick()) {
            casting = null;
            return null;
         } else {
            return c;
         }
      }
   }

   @Nullable
   public static String castingSlotKey() {
      RelicClientState.Casting c = casting();
      if (c != null) {
         return c.slot() == Slot.TOME ? "tome" : "scroll";
      } else {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.level != null) {
            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (active != null && active.slot() == Slot.GRIMOIRE.ordinal()) {
               return "grimoire";
            }
         }

         return null;
      }
   }

   @Nullable
   public static RelicClientState.Refusal lastRefusal() {
      return lastRefusal;
   }

   @Nullable
   public static RelicClientState.Refusal lastRefusal(String kind) {
      return refusalsByKind.get(kind);
   }

   @Nullable
   public static String gateRefusal(String placeId) {
      RelicClientState.Refusal r = gateRefusals.get(placeId);
      if (r != null && !r.langKey().isEmpty()) {
         if ("blockclover.relic.door.locked".equals(r.langKey()) && r.detail() > 0L) {
            int mins = (int)Math.max(1L, (r.detail() + 59999L) / 60000L);
            return I18n.get(r.langKey(), new Object[]{mins});
         } else {
            return I18n.get(r.langKey(), new Object[0]);
         }
      } else {
         return null;
      }
   }

   public static List<RelicChoiceRules.Member> gateParty(String placeId) {
      return gatePartyByPlace.getOrDefault(placeId, List.of());
   }

   @Nullable
   public static List<RelicChoicePaint.PartyMark> choiceParty() {
      return choiceParty;
   }

   public static long partyRevision() {
      return PARTY_REVISION.get();
   }

   private static RelicDefs defs() {
      return RelicData.bundled();
   }

   public record Casting(Slot slot, String relicId, long startTick, long endTick) {
   }

   public record Refusal(String kind, String code, String langKey, long detail, String scope, long receivedAtMs) {
   }
}
