package net.samuel.softandwet.fabric.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.architectury.platform.Platform;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.LoggerFactory;

public final class SoftAndWetClientConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Path FILE = Platform.getConfigFolder().resolve("jcraft_saw-client.json");
   private static SoftAndWetClientConfig instance = new SoftAndWetClientConfig();
   public SoftAndWetClientConfig.PlunderMenuMode plunderMenuMode = SoftAndWetClientConfig.PlunderMenuMode.POPUP;
   public boolean plunderWithoutStand = false;
   public boolean allBubblesAreBlue = false;

   public static SoftAndWetClientConfig get() {
      return instance;
   }

   public static void load() {
      if (Files.isRegularFile(FILE)) {
         try (BufferedReader reader = Files.newBufferedReader(FILE)) {
            SoftAndWetClientConfig loaded = (SoftAndWetClientConfig)GSON.fromJson(reader, SoftAndWetClientConfig.class);
            if (loaded != null && loaded.plunderMenuMode != null) {
               instance = loaded;
            }
         } catch (Exception var5) {
            LoggerFactory.getLogger("jcraft_saw").warn("Could not read Soft & Wet client config", var5);
         }
      } else {
         save();
      }
   }

   public static void save() {
      try {
         Files.createDirectories(FILE.getParent());

         try (BufferedWriter writer = Files.newBufferedWriter(FILE)) {
            GSON.toJson(instance, writer);
         }
      } catch (Exception var5) {
         LoggerFactory.getLogger("jcraft_saw").warn("Could not save Soft & Wet client config", var5);
      }

      SoftAndWetClientNetworking.syncOptions();
   }

   public static enum PlunderMenuMode {
      POPUP,
      CYCLE;
   }
}
