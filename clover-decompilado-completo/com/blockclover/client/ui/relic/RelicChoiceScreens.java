package com.blockclover.client.ui.relic;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.relic.RelicChoiceRules;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.TomeLecterns;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.worldgen.HageWorld;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RelicChoiceScreens {
   public static Supplier<List<RelicChoicePaint.PartyMark>> party = () -> null;
   public static Function<String, List<RelicChoiceRules.Member>> gateParty = place -> List.of();
   public static Function<String, String> gateRefusal = place -> null;
   public static Consumer<String> enter = place -> {};
   private static final long TAKE_DEBOUNCE_MS = 2000L;
   private static final Map<String, Long> TAKEN_AT = new HashMap<>();
   private static final Set<String> SHOWN = new HashSet<>();
   private static final List<String> PLACE_IDS = List.of("vault_three_vows", "hideout_cinder_kiln", "hideout_hollow_belfry");
   @Nullable
   private static List<PlaceDef> places;
   @Nullable
   private static String nearDoor;

   private RelicChoiceScreens() {
   }

   public static void register() {
      RelicChoiceRules.partyMax = ClientParties::size;
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide() && RelicSwitch.onHere() && e.getLevel().dimension() == HageWorld.LEVEL) {
            String place = lecternAt(e.getPos());
            if (place != null && openAt(place)) {
               e.setCanceled(true);
               e.setCancellationResult(InteractionResult.SUCCESS);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.isUseItem() && e.getHand() == InteractionHand.MAIN_HAND) {
            String place = aimedLecternProp(Minecraft.getInstance());
            if (place != null && openAt(place)) {
               e.setSwingHand(false);
               e.setCanceled(true);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
         if (Minecraft.getInstance().gui.screen() instanceof RelicChoiceScreen) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> doorTick());
      NeoForge.EVENT_BUS.addListener(e -> {
         SHOWN.clear();
         TAKEN_AT.clear();
         nearDoor = null;
      });
   }

   public static void offered(RelicPickOfferPayload offer) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.gui.screen() == null && !SHOWN.contains(offer.pickId()) && openAt(offer.dungeon())) {
            SHOWN.add(offer.pickId());
         }
      });
   }

   private static List<PlaceDef> places() {
      List<PlaceDef> list = places;
      if (list == null) {
         List<PlaceDef> var10 = new ArrayList();

         for (String id : PLACE_IDS) {
            String path = "/data/blockclover/relic/places/" + id + ".json";

            try (InputStream in = RelicChoiceScreens.class.getResourceAsStream(path)) {
               if (in != null) {
                  var10.add((PlaceDef)RelicDefs.parse(PlaceDef.CODEC, new String(in.readAllBytes(), StandardCharsets.UTF_8), id));
               }
            } catch (RuntimeException | IOException var9) {
               BlockClover.LOGGER.warn("Relic choice: place {} not read: {}", id, var9.getMessage());
            }
         }

         places = list = List.copyOf(var10);
      }

      return list;
   }

   @Nullable
   private static String lecternAt(BlockPos pos) {
      PlaceDef.Pos p = new PlaceDef.Pos(pos.getX(), pos.getY(), pos.getZ());
      PlaceDef.Pos above = new PlaceDef.Pos(pos.getX(), pos.getY() + 1, pos.getZ());

      for (PlaceDef d : places()) {
         if (d.vowWall().isPresent()) {
            List<PlaceDef.Pos> lecterns = d.vowWall().get().lecterns();
            if (lecterns.contains(p) || lecterns.contains(above)) {
               return d.id();
            }
         }

         if (d.caches().contains(p)) {
            return d.id();
         }
      }

      return null;
   }

   @Nullable
   static String aimedLecternProp(Minecraft mc) {
      if (mc.player != null
         && mc.level != null
         && mc.gui.screen() == null
         && mc.player.isAlive()
         && !mc.player.isSpectator()
         && RelicSwitch.onHere()
         && mc.level.dimension() == HageWorld.LEVEL) {
         RelicChoiceRules.Place vault = RelicChoiceRules.place("vault_three_vows");
         if (vault == null) {
            return null;
         } else {
            Vec3 eye = mc.player.getEyePosition(1.0F);
            Vec3[] shoulder = CloverShoulderAim.ray(mc.player);
            Vec3 start = shoulder != null ? shoulder[0] : eye;
            Vec3 dir = shoulder != null ? shoulder[1].subtract(start) : mc.player.getLookAngle();
            if (dir.lengthSqr() < 1.0E-8) {
               dir = mc.player.getLookAngle();
            } else {
               dir = dir.normalize();
            }

            double reach = Math.max(4.5, mc.player.blockInteractionRange());
            double rayMax = reach + start.distanceTo(eye) + 0.5;
            double bestT = Double.POSITIVE_INFINITY;

            for (String tomeId : vault.offers()) {
               Vec3 anchor = TomeLecterns.anchor(tomeId);
               if (anchor != null) {
                  double t = RelicChoiceRules.rayBoxHit(
                     start.x, start.y, start.z, dir.x, dir.y, dir.z, rayMax, RelicChoiceRules.lecternBox(anchor.x, anchor.y, anchor.z)
                  );
                  if (t >= 0.0 && t < bestT) {
                     bestT = t;
                  }
               }
            }

            if (!Double.isFinite(bestT)) {
               return null;
            } else {
               Vec3 hit = start.add(dir.scale(bestT));
               if (!hit.closerThan(eye, reach)) {
                  return null;
               } else {
                  if (bestT > 1.0E-4) {
                     BlockHitResult block = mc.level.clip(new ClipContext(start, hit, Block.OUTLINE, Fluid.NONE, mc.player));
                     if (block.getType() == Type.BLOCK && block.getLocation().distanceToSqr(start) + 1.0E-4 < hit.distanceToSqr(start)) {
                        return null;
                     }
                  }

                  return vault.id();
               }
            }
         }
      } else {
         return null;
      }
   }

   private static void doorTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null
         && mc.player.isAlive()
         && !mc.player.isSpectator()
         && mc.player.tickCount % 5 == 0
         && RelicSwitch.onHere()
         && mc.player.level().dimension() == HageWorld.LEVEL) {
         double x = mc.player.getX();
         double y = mc.player.getY();
         double z = mc.player.getZ();
         if (nearDoor == null) {
            if (mc.gui.screen() == null) {
               for (PlaceDef d : places()) {
                  if (gap(d.door(), x, y, z) <= 2.0 && released(d)) {
                     nearDoor = d.id();
                     boolean insideRoom = d.rooms().stream().anyMatch(r -> r.box().contains(x, y, z));
                     if (!insideRoom) {
                        openGate(d.id());
                     }

                     return;
                  }
               }
            }
         } else {
            for (PlaceDef dx : places()) {
               if (dx.id().equals(nearDoor) && (gap(dx.door(), x, y, z) > 6.0 || !released(dx))) {
                  nearDoor = null;
               }
            }
         }
      }
   }

   private static boolean released(PlaceDef d) {
      return ClientReleaseGate.bypass() || d.released(ClientReleaseGate.areas());
   }

   private static double gap(PlaceDef.Box b, double x, double y, double z) {
      double dx = Math.max(0.0, Math.max(b.min().x() - x, x - (b.max().x() + 1)));
      double dy = Math.max(0.0, Math.max(b.min().y() - y, y - (b.max().y() + 1)));
      double dz = Math.max(0.0, Math.max(b.min().z() - z, z - (b.max().z() + 1)));
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public static boolean openTome(@Nullable RelicPickOfferPayload offer) {
      if (!RelicSwitch.onHere()) {
         return false;
      } else if (offer != null && !pending(offer)) {
         return false;
      } else {
         return offer == null && RelicClientState.ownedTomes().keySet().size() < RelicCatalog.get().tomes.size()
            ? false
            : open(new RelicChoiceScreen(RelicChoiceScreen.Kind.TOME, offer, offer != null ? offer.dungeon() : null));
      }
   }

   public static boolean openScroll(RelicPickOfferPayload offer) {
      return RelicSwitch.onHere() && pending(offer) ? open(new RelicChoiceScreen(RelicChoiceScreen.Kind.SCROLL, offer, offer.dungeon())) : false;
   }

   public static boolean openGate(String place) {
      if (RelicSwitch.onHere() && RelicChoiceRules.place(place) != null) {
         for (PlaceDef d : places()) {
            if (d.id().equals(place) && !released(d)) {
               return false;
            }
         }

         if (!open(new RelicChoiceScreen(RelicChoiceScreen.Kind.GATE, null, place))) {
            return false;
         } else {
            nearDoor = place;
            if (Minecraft.getInstance().getConnection() != null) {
               ClientPacketDistributor.sendToServer(RelicEnterPayload.query(place), new CustomPacketPayload[0]);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean openAt(String place) {
      for (RelicPickOfferPayload o : RelicClientState.offers()) {
         if (o.dungeon().equals(place)) {
            RelicChoiceRules.Place p = RelicChoiceRules.place(place);
            return p != null && !p.tome() ? openScroll(o) : openTome(o);
         }
      }

      RelicChoiceRules.Place p = RelicChoiceRules.place(place);
      return p != null && p.tome() && openTome(null);
   }

   public static boolean qaClick(String id) {
      return Minecraft.getInstance().gui.screen() instanceof RelicChoiceScreen s && s.click(id);
   }

   @Nullable
   public static RelicChoiceRules.Choice qaChoice() {
      return Minecraft.getInstance().gui.screen() instanceof RelicChoiceScreen s ? s.choice() : null;
   }

   static void markTaken(String pickId) {
      TAKEN_AT.put(pickId, Util.getMillis());
   }

   private static boolean pending(RelicPickOfferPayload offer) {
      Long sent = TAKEN_AT.get(offer.pickId());
      return sent != null && Util.getMillis() - sent < 2000L ? false : RelicClientState.state().pick(offer.pickId()).isPresent();
   }

   private static boolean open(RelicChoiceScreen screen) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return false;
      } else {
         mc.gui.setScreen(screen);
         return true;
      }
   }
}
