package com.blockclover.client.magic.book;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastTable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class CloverBookCarry {
   private static final Map<String, CloverBookCarry> PLACES = new HashMap<>();
   private final CloverCastTable.Anchor anchor;
   private final Vector3f offset;
   private final Quaternionf rotation;
   private final float scale;

   private CloverBookCarry(String name) {
      CloverCastTable table = CloverCastTable.get();
      JsonObject placement = table.placements().get(name);
      this.anchor = table.anchors().get(placement.get("anchor").getAsString());
      this.offset = vector(placement, "at");
      Vector3f rot = vector(placement, "rot").mul((float) (Math.PI / 180.0));
      this.rotation = new Quaternionf().rotationZYX(rot.z, rot.y, rot.x);
      this.scale = placement.get("scale").getAsFloat();
   }

   private static Vector3f vector(JsonObject row, String key) {
      JsonArray v = row.getAsJsonArray(key);
      return new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat());
   }

   static CloverBookCarry of(AbstractClientPlayer player) {
      JsonObject selection = CloverCastTable.get().json().getAsJsonObject("equippedCarry");
      String outfit = ClientAppearances.effective(player.getUUID()).outfit();
      JsonElement selected = selection.getAsJsonObject("outfits").get(outfit);
      String id = selected == null ? selection.get("fallback").getAsString() : selected.getAsString();
      return PLACES.computeIfAbsent(id, CloverBookCarry::new);
   }

   Matrix4f anchor(Matrix4fc feet, ComboOneMotion.Pose pose) {
      double[] point = this.anchor.at();
      float x = (float)point[0];
      float y = (float)point[1];
      float z = (float)point[2];
      return new Matrix4f(feet).scale(0.0625F).mul(pose.boneMatrix(this.anchor.bone(), y, new Matrix4f())).translate(x, y, z).scale(16.0F);
   }

   Matrix4f place(Matrix4f anchorFrame) {
      return anchorFrame.translate(this.offset).rotate(this.rotation).scale(this.scale);
   }
}
