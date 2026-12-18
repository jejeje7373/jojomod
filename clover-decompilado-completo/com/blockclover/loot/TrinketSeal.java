package com.blockclover.loot;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

public final class TrinketSeal {
   private TrinketSeal() {
   }

   public static String sign(byte[] key, RoadTrinkets.Owned piece) {
      try {
         Mac mac = Mac.getInstance("HmacSHA256");
         mac.init(new SecretKeySpec(key, "HmacSHA256"));
         StringBuilder text = new StringBuilder("v1");

         for (String field : new String[]{piece.id(), piece.base(), piece.rarity(), Boolean.toString(piece.bound()), piece.source()}) {
            text.append('|').append(field.length()).append(':').append(field);
         }

         return HexFormat.of().formatHex(mac.doFinal(text.toString().getBytes(StandardCharsets.UTF_8)));
      } catch (GeneralSecurityException var8) {
         throw new IllegalStateException("HmacSHA256 unavailable", var8);
      }
   }

   public static boolean valid(byte[] key, RoadTrinkets.Owned piece, @Nullable String seal) {
      return seal != null && !seal.isEmpty()
         ? MessageDigest.isEqual(sign(key, piece).getBytes(StandardCharsets.US_ASCII), seal.getBytes(StandardCharsets.US_ASCII))
         : false;
   }
}
