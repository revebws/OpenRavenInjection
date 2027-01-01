package io.github.raveninjection.agent.weave;

import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.service.IGlobalPropertyService;
import org.spongepowered.asm.service.IPropertyKey;

public final class RavenProperties implements IGlobalPropertyService {
   private final Map<String, Object> values = new HashMap<>();

   @Override
   public IPropertyKey resolveKey(String text) {
      return new RavenProperties.Key(text);
   }

   @Override
   public <T> T getProperty(IPropertyKey iPropertyKey) {
      return (T)this.values.get(iPropertyKey.toString());
   }

   @Override
   public void setProperty(IPropertyKey iPropertyKey, Object object) {
      this.values.put(iPropertyKey.toString(), object);
   }

   @Override
   public <T> T getProperty(IPropertyKey iPropertyKey, T object) {
      Object property = this.getProperty(iPropertyKey);
      return (T)(property == null ? object : property);
   }

   @Override
   public String getPropertyString(IPropertyKey iPropertyKey, String text) {
      Object object = this.values.get(iPropertyKey.toString());
      return object == null ? text : object.toString();
   }

   private static final class Key implements IPropertyKey {
      private final String name;

      Key(String text) {
         this.name = text;
      }

      @Override
      public String toString() {
         return this.name;
      }
   }
}
