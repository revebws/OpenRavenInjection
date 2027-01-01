package io.github.raveninjection.agent;

import io.github.raveninjection.asm.tree.ClassNode;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

final class FrameSchemaProbe {
   private FrameSchemaProbe() {
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, Path path2) throws Exception {
      return run(instrumentation, type, path, path2, false);
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, Path path2, boolean flag) throws Exception {
      try (WeavePlan weavePlan = new WeavePlan(instrumentation, type, path, !flag)) {
         if (!weavePlan.failures.isEmpty()) {
            throw new IllegalStateException(weavePlan.failures.toString());
         }

         RuntimeLibraries.install(instrumentation, type, path2);
         weavePlan.payload.configureAliases();
         MethodLinks methodLinks = new MethodLinks(instrumentation, type, path2, weavePlan.payload);
         final LinkedHashMap linkedHashMap = new LinkedHashMap();
         ArrayList<SchemaExternalizer> arrayList = new ArrayList<>();
         int index = 0;

         try {
            ClassDefiner classDefiner = new ClassDefiner(instrumentation, type);

            for (Entry entry : weavePlan.generated.entrySet()) {
               classDefiner.define(((String)entry.getKey()).replace('/', '.'), (byte[])entry.getValue());
            }

            for (Entry entry2 : weavePlan.transformed.entrySet()) {
               SchemaExternalizer schemaExternalizer = new SchemaExternalizer(
                  weavePlan.originals.get(entry2.getKey()), (ClassNode)entry2.getValue(), methodLinks, weavePlan.sourceInitializers.get(((ClassNode)entry2.getValue()).name)
               );
               if (!FrameProbe.schema(weavePlan.originals.get(entry2.getKey())).equals(FrameProbe.schema(schemaExternalizer.host))) {
                  throw new IllegalStateException("The transformed class schema changed: " + ((Class)entry2.getKey()).getName());
               }

               if (schemaExternalizer.stateBytes != null) {
                  weavePlan.payload.addGenerated(schemaExternalizer.stateName, schemaExternalizer.stateBytes);
               }

               weavePlan.payload.addGenerated(schemaExternalizer.companionName, schemaExternalizer.companion);
               new ClassDefiner(instrumentation, (Class<?>)entry2.getKey()).define(schemaExternalizer.gameCompanionName.replace('/', '.'), schemaExternalizer.gameCompanion);
               arrayList.add(schemaExternalizer);
               linkedHashMap.put((Class)entry2.getKey(), schemaExternalizer.host);
               index += schemaExternalizer.movedMethods;
            }

            AccessorLinks accessorLinks = new AccessorLinks(weavePlan, methodLinks);
            weavePlan.payload.accessors(accessorLinks);

            for (SchemaExternalizer schemaExternalizer2 : arrayList) {
               Class.forName(schemaExternalizer2.companionName.replace('/', '.'), false, weavePlan.payload).getDeclaredMethods();
            }

            methodLinks.verifyLinks();
            if (flag) {
               Map map = weavePlan.report();
               map.put("schemaAndLinksVerified", true);
               map.put("externalizedMethods", index);
               map.put("accessorInterfacesAdapted", accessorLinks.size());
               return map;
            }

            final HashSet hashSet = new HashSet();
            ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
               @Override
               public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
                  byte[] byteValues = (byte[])linkedHashMap.get(typex);
                  if (byteValues != null) {
                     hashSet.add(typex);
                  }

                  return byteValues;
               }
            };
            instrumentation.addTransformer(classFileTransformer, true);

            Map map2;
            try {
               MethodLinks.retransform(instrumentation, (Class[])linkedHashMap.keySet().toArray(new Class[0]));
               if (hashSet.size() != linkedHashMap.size()) {
                  throw new IllegalStateException("Some frame hook classes were not installed");
               }

               map2 = FrameProbe.run(instrumentation, type, path2);
            } finally {
               instrumentation.removeTransformer(classFileTransformer);
               MethodLinks.retransform(instrumentation, (Class[])linkedHashMap.keySet().toArray(new Class[0]));
            }

            map2.put("sourceHooksExecutedWithStableSchema", true);
            map2.put("externalizedMethods", index);
            map2.put("resolvedCallSites", methodLinks.linkedCount());
            map2.put("hostCodeInstalled", false);
            map2.put("originalCodeRestored", true);
            return map2;
         } finally {
            methodLinks.close();
         }
      }
   }
}
