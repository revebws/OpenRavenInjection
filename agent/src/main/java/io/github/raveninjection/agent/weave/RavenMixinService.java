package io.github.raveninjection.agent.weave;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.tree.ClassNode;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.logging.LoggerAdapterDefault;
import org.spongepowered.asm.mixin.MixinEnvironment.Phase;
import org.spongepowered.asm.service.IAdviceProvider;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IFeatureValidator;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.MixinServiceAbstract;

public final class RavenMixinService extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
   @Override
   public String getName() {
      return "Raven Injection detached weaver";
   }

   @Override
   public boolean isValid() {
      return WeaveContext.current != null;
   }

   @Override
   public Phase getInitialPhase() {
      return Phase.DEFAULT;
   }

   @Override
   public IClassProvider getClassProvider() {
      return this;
   }

   @Override
   public IClassBytecodeProvider getBytecodeProvider() {
      return this;
   }

   @Override
   public ITransformerProvider getTransformerProvider() {
      return null;
   }

   @Override
   public IClassTracker getClassTracker() {
      return null;
   }

   @Override
   public IMixinAuditTrail getAuditTrail() {
      return null;
   }

   @Override
   public IFeatureValidator getFeatureValidator() {
      return null;
   }

   @Override
   public IAdviceProvider getAdviceProvider() {
      return null;
   }

   @Override
   public Collection<String> getPlatformAgents() {
      return Collections.emptyList();
   }

   @Override
   public IContainerHandle getPrimaryContainer() {
      return new ContainerHandleVirtual("RavenInjection");
   }

   @Override
   public InputStream getResourceAsStream(String text) {
      return WeaveContext.current.resource(text);
   }

   @Override
   protected ILogger createLogger(String text) {
      return new LoggerAdapterDefault(text);
   }

   @Override
   public URL[] getClassPath() {
      return new URL[0];
   }

   @Override
   public Class<?> findClass(String text) throws ClassNotFoundException {
      return this.findClass(text, false);
   }

   @Override
   public Class<?> findClass(String text, boolean flag) throws ClassNotFoundException {
      try {
         return Class.forName(text, flag, this.getClass().getClassLoader());
      } catch (ClassNotFoundException exception) {
         return Class.forName(text, flag, WeaveContext.current.game);
      }
   }

   @Override
   public Class<?> findAgentClass(String text, boolean flag) throws ClassNotFoundException {
      return Class.forName(text, flag, this.getClass().getClassLoader());
   }

   @Override
   public ClassNode getClassNode(String text) throws ClassNotFoundException, IOException {
      return this.getClassNode(text, false);
   }

   @Override
   public ClassNode getClassNode(String text, boolean flag) throws ClassNotFoundException, IOException {
      return this.getClassNode(text, flag, 8);
   }

   @Override
   public ClassNode getClassNode(String text, boolean flag, int index) throws ClassNotFoundException, IOException {
      String text2 = text.replace('.', '/');
      byte[] byteValues = WeaveContext.current.bytecode(text2);
      ClassReader classReader;
      if (byteValues != null) {
         classReader = new ClassReader(byteValues);
      } else {
         try (InputStream resourceAsStream = this.getResourceAsStream(text2 + ".class")) {
            if (resourceAsStream == null) {
               throw new ClassNotFoundException(text);
            }

            classReader = new ClassReader(resourceAsStream);
         }
      }

      ClassNode classNode = new ClassNode();
      classReader.accept(classNode, index);
      return classNode;
   }
}
