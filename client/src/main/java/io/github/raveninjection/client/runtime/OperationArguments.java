package io.github.raveninjection.client.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

public final class OperationArguments {
   private OperationArguments() {
   }

   public static Operation<Object> withReceiver(Operation<?> original, Object receiver) {
      return arguments -> {
         Object[] forwarded = new Object[arguments.length + 1];
         forwarded[0] = receiver;
         System.arraycopy(arguments, 0, forwarded, 1, arguments.length);
         return original.call(forwarded);
      };
   }
}
