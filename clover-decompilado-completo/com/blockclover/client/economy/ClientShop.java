package com.blockclover.client.economy;

import com.blockclover.BlockClover;
import com.blockclover.economy.ShopPayloads;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientShop {
   @Nullable
   private static ShopPayloads.State state;
   private static long stateAt;
   private static int stateVersion;
   @Nullable
   private static ShopPayloads.Answer answer;
   private static int answerVersion;
   private static volatile long visitedUtcDay = Long.MIN_VALUE;
   @Nullable
   private static volatile Long visitedUtcDayOverride;

   private ClientShop() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.register(ShopPayloads.State.TYPE, (p, context) -> {
            state = p;
            stateAt = Util.getMillis();
            stateVersion++;
         });
         e.register(ShopPayloads.Answer.TYPE, (p, context) -> {
            answer = p;
            answerVersion++;
         });
      });
      NeoForge.EVENT_BUS.addListener(e -> Util.ioPool().execute(ClientShop::loadVisitedDay));
      NeoForge.EVENT_BUS.addListener(e -> {
         state = null;
         answer = null;
         stateVersion = 0;
         answerVersion = 0;
         visitedUtcDayOverride = null;
      });
   }

   public static long currentUtcDay() {
      return LocalDate.now(ZoneOffset.UTC).toEpochDay();
   }

   public static boolean isOutfitsFreshToday() {
      return isOutfitsFreshOn(currentUtcDay());
   }

   public static boolean isOutfitsFreshOn(long utcEpochDay) {
      Long override = visitedUtcDayOverride;
      return override != null ? override != utcEpochDay : visitedUtcDay != utcEpochDay;
   }

   public static void markVisitedToday() {
      long today = currentUtcDay();
      if (visitedUtcDayOverride != null) {
         visitedUtcDayOverride = today;
      } else {
         if (visitedUtcDay != today) {
            visitedUtcDay = today;
            Util.ioPool().execute(() -> saveVisitedDay(today));
         }
      }
   }

   public static void setVisitedDayOverride(@Nullable Long utcEpochDay) {
      visitedUtcDayOverride = utcEpochDay;
   }

   @Nullable
   private static Path visitedDayFile() {
      Minecraft mc = Minecraft.getInstance();
      return mc != null && mc.gameDirectory != null ? mc.gameDirectory.toPath().resolve("config").resolve("blockclover-shop-day.txt") : null;
   }

   private static void loadVisitedDay() {
      Path file = visitedDayFile();
      if (file != null && Files.isRegularFile(file)) {
         try {
            long parsed = Long.parseLong(Files.readString(file, StandardCharsets.UTF_8).trim());
            if (parsed > visitedUtcDay) {
               visitedUtcDay = parsed;
            }
         } catch (NumberFormatException | IOException var3) {
         }
      }
   }

   private static void saveVisitedDay(long day) {
      Path file = visitedDayFile();
      if (file != null) {
         try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Long.toString(day) + "\n", StandardCharsets.UTF_8);
         } catch (IOException var4) {
            BlockClover.LOGGER.debug("Could not persist outfit shop visited day: {}", var4.getMessage());
         }
      }
   }

   @Nullable
   public static ShopPayloads.State state() {
      return state;
   }

   public static int stateVersion() {
      return stateVersion;
   }

   public static long secondsLeft() {
      return state == null ? 0L : Math.max(0L, state.secondsLeft() - (Util.getMillis() - stateAt) / 1000L);
   }

   @Nullable
   public static ShopPayloads.Answer answer() {
      return answer;
   }

   public static int answerVersion() {
      return answerVersion;
   }

   public static void request() {
      ClientPacketDistributor.sendToServer(new ShopPayloads.Request(), new CustomPacketPayload[0]);
   }

   public static void buy(String id, int price) {
      answer = null;
      ClientPacketDistributor.sendToServer(new ShopPayloads.Buy(id, price), new CustomPacketPayload[0]);
   }
}
