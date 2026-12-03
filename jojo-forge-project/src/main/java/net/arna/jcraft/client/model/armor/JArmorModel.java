package net.arna.jcraft.client.model.armor;

public class JArmorModel {
   protected final String modelName;
   protected final String textureName;

   public JArmorModel(String name) {
      this(name, name);
   }

   public JArmorModel(String modelName, String textureName) {
      this.modelName = modelName;
      this.textureName = textureName;
   }
}
