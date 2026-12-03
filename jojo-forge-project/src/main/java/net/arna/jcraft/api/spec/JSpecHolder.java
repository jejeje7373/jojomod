package net.arna.jcraft.api.spec;

public interface JSpecHolder {
   void setSpecType(SpecType var1);

   JSpec<?, ?> getSpec();

   void setAnimation(String var1, float var2);
}
