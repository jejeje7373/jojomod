package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.SetAppearancePayload;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class AppearanceScenario implements ClientQaScenario {
   private static final String ASTA = "asta_black_bulls";

   @Override
   public String description() {
      return "Appearance: command and sync, composed textures, payload checks and rate limit, kept on death, reset";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   @Nullable
   private static CloverAppearance own(Minecraft mc) {
      return ClientAppearances.stored(mc.player.getUUID());
   }

   private static boolean ownIs(Minecraft mc, CloverAppearance expected) {
      return expected.equals(own(mc));
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      CloverAppearance defaults = CloverAppearanceRules.defaults();
      CloverAppearance asta = AppearanceCatalog.get().portraits().get("asta");
      CloverAppearance commoner = AppearanceCatalog.get().portraits().get("commoner");
      CloverAppearance astaSpiky = asta.with("hairStyle", "spiky");
      script.command("reset_start", game, 1.0F, "clover appearance reset @a");
      script.check("synced_defaults", game, 2.0F, mc -> ownIs(mc, defaults));
      script.command("set_commoner", game, 2.1F, "execute as @p run clover appearance preset commoner");
      script.check("synced_commoner", game, 2.65F, mc -> ownIs(mc, commoner));
      script.command("set_asta", game, 2.8F, "execute as @p run clover appearance preset asta");
      script.check("synced_asta", game, 3.5F, mc -> ownIs(mc, asta));
      script.action("compose_asta", game, 3.6F, AppearanceScenario::composeAndCheck);
      script.action(
         "payload_unknown_option",
         game,
         4.5F,
         (mc, s) -> ClientPacketDistributor.sendToServer(SetAppearancePayload.of("outfit", "pirate_king"), new CustomPacketPayload[0])
      );
      script.check("unknown_option_refused", game, 5.3F, mc -> ownIs(mc, asta));
      script.action(
         "payload_unknown_field",
         game,
         6.0F,
         (mc, s) -> ClientPacketDistributor.sendToServer(SetAppearancePayload.of("cape", "red"), new CustomPacketPayload[0])
      );
      script.check("unknown_field_refused", game, 6.8F, mc -> ownIs(mc, asta));
      script.action("payload_good_then_too_soon", game, 7.5F, (mc, s) -> {
         ClientPacketDistributor.sendToServer(SetAppearancePayload.of("hairStyle", "spiky"), new CustomPacketPayload[0]);
         ClientPacketDistributor.sendToServer(SetAppearancePayload.of("eyeShape", "narrow"), new CustomPacketPayload[0]);
      });
      script.check("good_applied_second_dropped", game, 8.3F, mc -> ownIs(mc, astaSpiky));
      script.command("kill_player", game, 9.0F, "kill @a");
      script.action("respawn", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.check("kept_on_death", game, 2.0F, mc -> ownIs(mc, astaSpiky));
      script.command("reset_end", game, 2.5F, "clover appearance reset @a");
      script.check("reset_synced", game, 3.5F, mc -> ownIs(mc, defaults));
      script.action("log_end", game, 3.6F, (mc, s) -> s.log("end: " + own(mc) + ", " + AppearanceTextures.stats()));
      script.done(game, 4.0F);
   }

   private static void composeAndCheck(Minecraft mc, ClientAudit.Script s) throws Exception {
      CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
      long start = System.nanoTime();
      AppearanceTextures.ComposedLook composed = AppearanceTextures.look(look);
      double ms = (System.nanoTime() - start) / 1000000.0;
      s.log(String.format(Locale.ROOT, "composed %s in %.1f ms (%s)", look, ms, AppearanceTextures.stats()));
      if (composed.failed()) {
         s.fail("compose errors: " + composed.errors());
      }

      List<String> ids = composed.textures().stream().map(CloverLookComposer.Texture::id).toList();
      if (!ids.equals(List.of("body", "hair", "outfit", "emblem"))) {
         s.fail("Asta's portrait is missing a texture: " + ids);
      }

      for (CloverLookComposer.Texture texture : composed.textures()) {
         int opaque = texture.opaque();
         s.log(
            String.format(
               Locale.ROOT,
               "texture %s (%s): %dx%d, %d opaque texels, sha256 %s",
               texture.id(),
               texture.geo(),
               texture.width(),
               texture.height(),
               opaque,
               sha256(texture.argb())
            )
         );
         boolean emblem = texture.id().equals("emblem");
         int expectedWidth = emblem ? 80 : 256;
         int expectedHeight = emblem ? 64 : 256;
         if (texture.width() != expectedWidth || texture.height() != expectedHeight || texture.argb().length != expectedWidth * expectedHeight) {
            s.fail("texture " + texture.id() + " is " + texture.width() + "x" + texture.height() + ", expected " + expectedWidth + "x" + expectedHeight);
         }

         if (emblem && (texture.mips().size() != 1 || texture.mips().getFirst().width() != 40 || texture.mips().getFirst().height() != 32)) {
            s.fail("Asta's emblem is missing its authored 40x32 mip");
         }

         if (opaque == 0) {
            s.fail("texture " + texture.id() + " is empty");
         }
      }

      CloverLookComposer.Texture outfit = composed.texture("outfit");
      if (outfit == null || !outfit.geo().equals("outfit_asta_black_bulls.geo.json")) {
         s.fail("the outfit texture is not the Black Bulls one: " + (outfit == null ? "none" : outfit.geo()));
      }

      AppearanceTextures.ComposedLook other = AppearanceTextures.look(look.with("hairColor", "silver"));
      if (other.texture("outfit") != outfit) {
         s.fail("the outfit texture is not shared between looks that wear the same outfit");
      }

      if (other.body() == composed.body()) {
         s.fail("a different hair colour gave the same body texture object");
      }

      AppearanceTextures.ComposedLook commonerLook = AppearanceTextures.look(AppearanceCatalog.get().portraits().get("commoner"));
      if (commonerLook.failed() || commonerLook.texture("emblem") != null) {
         s.fail("Commoner should load cleanly without a squad emblem: " + commonerLook.errors());
      }

      CloverLookComposer.Texture commoner = commonerLook.texture("outfit");
      if (commoner == null || outfit == null || Arrays.equals(commoner.argb(), outfit.argb())) {
         s.fail("the commoner and Black Bulls outfit textures are the same");
      }

      s.log("after the extra looks: " + AppearanceTextures.stats());
   }

   private static String sha256(int[] argb) throws Exception {
      ByteBuffer rgba = ByteBuffer.allocate(argb.length * 4);

      for (int texel : argb) {
         rgba.put((byte)(texel >> 16)).put((byte)(texel >> 8)).put((byte)texel).put((byte)(texel >>> 24));
      }

      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(rgba.array()));
   }
}
