package com.tires.vulkan;

import com.tires.RenderAPI;
import com.tires.RenderEngine;
import com.tires.logging.TiresLog;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.KHRSurface;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkClearColorValue;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkInstanceCreateInfo;
import org.lwjgl.vulkan.VkLayerProperties;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkRenderPassBeginInfo;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.lwjgl.vulkan.VkViewport;
import org.lwjgl.vulkan.VkExtensionProperties.Buffer;

public class VulkanRenderEngine implements RenderEngine {
   private static final int MAX_FRAMES_IN_FLIGHT = 2;
   private static final String VERTEX_SHADER = "#version 450\nlayout(location = 0) in vec2 inPos;\nvoid main() { gl_Position = vec4(inPos, 0.0, 1.0); }\n";
   private static final String FRAGMENT_SHADER = "#version 450\nlayout(location = 0) out vec4 outColor;\nvoid main() { outColor = vec4(1.0, 0.25, 0.6, 1.0); }\n";
   private VkInstance instance;
   private VkPhysicalDevice physicalDevice;
   private VkDevice device;
   private VkQueue graphicsQueue;
   private VkQueue presentQueue;
   private int graphicsQueueFamilyIndex = -1;
   private int presentQueueFamilyIndex = -1;
   private VulkanSwapchain swapchain;
   private VulkanPipeline pipeline;
   private long commandPool;
   private final List<VkCommandBuffer> commandBuffers = new ArrayList<>();
   private final long[] imageAvailableSemaphores = new long[2];
   private final long[] renderFinishedSemaphores = new long[2];
   private final long[] inFlightFences = new long[2];
   private long vertexBuffer;
   private long vertexBufferMemory;
   private byte[] vertexSpirV;
   private byte[] fragmentSpirV;
   private int width;
   private int height;
   private boolean initialized;
   private boolean pipelineReady;
   private int currentFrame;
   private int currentImageIndex;
   private boolean frameActive;
   private boolean frameRecorded;
   private boolean swapchainNeedsRecreate;
   private String deviceName = "unknown GPU";
   private long framesRendered;
   private final float[] clearColorValues = new float[]{0.0F, 0.0F, 0.0F, 1.0F};

   public VulkanRenderEngine(int index, int index2) {
      this.width = index;
      this.height = index2;
   }

   @Override
   public RenderAPI api() {
      return RenderAPI.VULKAN;
   }

   @Override
   public void init() {
      this.init(0L, this.width, this.height);
   }

   public void init(long time, int index, int index2) {
      if (!this.initialized) {
         this.width = index;
         this.height = index2;

         try {
            this.createInstance();
            this.selectPhysicalDevice();
            this.createLogicalDevice();
            if (time != 0L) {
               this.buildPresentation(time);
            }
         } catch (Throwable exception) {
            this.shutdown();
            if (exception instanceof RuntimeException) {
               throw (RuntimeException)exception;
            }

            if (exception instanceof Error) {
               throw (Error)exception;
            }

            throw new IllegalStateException(exception);
         }

         this.initialized = true;
      }
   }

   private void createInstance() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkApplicationInfo vkApplicationInfo = VkApplicationInfo.calloc(memoryStack);
         vkApplicationInfo.sType(0);
         vkApplicationInfo.pApplicationName(memoryStack.UTF8("Tires"));
         vkApplicationInfo.applicationVersion(VK10.VK_MAKE_VERSION(1, 0, 0));
         vkApplicationInfo.pEngineName(memoryStack.UTF8("Tires"));
         vkApplicationInfo.engineVersion(VK10.VK_MAKE_VERSION(1, 0, 0));
         vkApplicationInfo.apiVersion(VK10.VK_API_VERSION_1_0);
         PointerBuffer pointerBuffer = memoryStack.mallocPointer(2);
         int index = 0;
         if (this.instanceExtensionPresent(memoryStack, "VK_KHR_surface")) {
            pointerBuffer.put(index++, memoryStack.UTF8("VK_KHR_surface"));
         }

         String property = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
         if (property.contains("win") && this.instanceExtensionPresent(memoryStack, "VK_KHR_win32_surface")) {
            pointerBuffer.put(index++, memoryStack.UTF8("VK_KHR_win32_surface"));
         }

         pointerBuffer.flip();
         boolean flag = this.instanceLayerPresent(memoryStack, "VK_LAYER_KHRONOS_validation");
         if (!flag) {
            TiresLog.warn("VK_LAYER_KHRONOS_validation not found, skipping the validation layer");
         }

         PointerBuffer pointerBuffer2 = memoryStack.mallocPointer(1);
         int index2 = 0;
         if (flag) {
            pointerBuffer2.put(index2++, memoryStack.UTF8("VK_LAYER_KHRONOS_validation"));
         }

         pointerBuffer2.flip();
         VkInstanceCreateInfo vkInstanceCreateInfo = VkInstanceCreateInfo.calloc(memoryStack);
         vkInstanceCreateInfo.sType(1);
         vkInstanceCreateInfo.pApplicationInfo(vkApplicationInfo);
         if (index > 0) {
            vkInstanceCreateInfo.ppEnabledExtensionNames(pointerBuffer);
         }

         if (index2 > 0) {
            vkInstanceCreateInfo.ppEnabledLayerNames(pointerBuffer2);
         }

         PointerBuffer pointerBuffer3 = memoryStack.mallocPointer(1);
         int index3 = VK10.vkCreateInstance(vkInstanceCreateInfo, null, pointerBuffer3);
         if (index3 != 0) {
            throw new IllegalStateException("Failed to create Vulkan instance: " + index3);
         }

         this.instance = new VkInstance(pointerBuffer3.get(0), vkInstanceCreateInfo);
      }
   }

   private boolean instanceExtensionPresent(MemoryStack memoryStack, String text) {
      IntBuffer intBuffer = memoryStack.mallocInt(1);
      int index = VK10.vkEnumerateInstanceExtensionProperties((ByteBuffer)null, intBuffer, null);
      if (index == 0 && intBuffer.get(0) != 0) {
         Buffer buffer = VkExtensionProperties.calloc(intBuffer.get(0), memoryStack);
         int index2 = VK10.vkEnumerateInstanceExtensionProperties((ByteBuffer)null, intBuffer, buffer);
         if (index2 != 0) {
            return false;
         }

         for (int i = 0; i < buffer.capacity(); i++) {
            if (text.equals(buffer.get(i).extensionNameString())) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private boolean instanceLayerPresent(MemoryStack memoryStack, String text) {
      IntBuffer intBuffer = memoryStack.mallocInt(1);
      int index = VK10.vkEnumerateInstanceLayerProperties(intBuffer, null);
      if (index == 0 && intBuffer.get(0) != 0) {
         org.lwjgl.vulkan.VkLayerProperties.Buffer buffer = VkLayerProperties.calloc(intBuffer.get(0), memoryStack);
         int index2 = VK10.vkEnumerateInstanceLayerProperties(intBuffer, buffer);
         if (index2 != 0) {
            return false;
         }

         for (int i = 0; i < buffer.capacity(); i++) {
            if (text.equals(buffer.get(i).layerNameString())) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void selectPhysicalDevice() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         IntBuffer intBuffer = memoryStack.mallocInt(1);
         int index = VK10.vkEnumeratePhysicalDevices(this.instance, intBuffer, null);
         if (index != 0 || intBuffer.get(0) == 0) {
            throw new IllegalStateException("Failed to find GPUs with Vulkan support: " + index);
         }

         PointerBuffer pointerBuffer = memoryStack.mallocPointer(intBuffer.get(0));
         int index2 = VK10.vkEnumeratePhysicalDevices(this.instance, intBuffer, pointerBuffer);
         if (index2 != 0) {
            throw new IllegalStateException("Failed to enumerate physical devices: " + index2);
         }

         VkPhysicalDevice vkPhysicalDevice = null;
         long time = -1L;
         int index3 = -1;
         int index4 = -1;

         for (int i = 0; i < intBuffer.get(0); i++) {
            VkPhysicalDevice vkPhysicalDevice2 = new VkPhysicalDevice(pointerBuffer.get(i), this.instance);
            int[] queueFamilies = this.findQueueFamilies(vkPhysicalDevice2, 0L);
            if (queueFamilies != null && this.supportsSwapchainExtension(vkPhysicalDevice2)) {
               VkPhysicalDeviceProperties vkPhysicalDeviceProperties = VkPhysicalDeviceProperties.calloc(memoryStack);
               VK10.vkGetPhysicalDeviceProperties(vkPhysicalDevice2, vkPhysicalDeviceProperties);
               VkPhysicalDeviceFeatures vkPhysicalDeviceFeatures = VkPhysicalDeviceFeatures.calloc(memoryStack);
               VK10.vkGetPhysicalDeviceFeatures(vkPhysicalDevice2, vkPhysicalDeviceFeatures);
               if (vkPhysicalDeviceFeatures.geometryShader()) {
                  long time2 = vkPhysicalDeviceProperties.deviceType() == 2 ? 1000L : 0L;
                  if (time2 > time) {
                     time = time2;
                     vkPhysicalDevice = vkPhysicalDevice2;
                     index3 = queueFamilies[0];
                     index4 = queueFamilies[1];
                     this.deviceName = vkPhysicalDeviceProperties.deviceNameString();
                  }
               }
            }
         }

         if (vkPhysicalDevice == null) {
            for (int j = 0; j < intBuffer.get(0); j++) {
               VkPhysicalDevice vkPhysicalDevice3 = new VkPhysicalDevice(pointerBuffer.get(j), this.instance);
               int[] queueFamilies2 = this.findQueueFamilies(vkPhysicalDevice3, 0L);
               if (queueFamilies2 != null) {
                  vkPhysicalDevice = vkPhysicalDevice3;
                  index3 = queueFamilies2[0];
                  index4 = queueFamilies2[1];
                  VkPhysicalDeviceProperties vkPhysicalDeviceProperties2 = VkPhysicalDeviceProperties.calloc(memoryStack);
                  VK10.vkGetPhysicalDeviceProperties(vkPhysicalDevice3, vkPhysicalDeviceProperties2);
                  this.deviceName = vkPhysicalDeviceProperties2.deviceNameString();
                  break;
               }
            }
         }

         if (vkPhysicalDevice == null || index3 < 0) {
            throw new IllegalStateException("No suitable Vulkan queue family found");
         }

         this.physicalDevice = vkPhysicalDevice;
         this.graphicsQueueFamilyIndex = index3;
         this.presentQueueFamilyIndex = index4 >= 0 ? index4 : index3;
         TiresLog.info("Vulkan device selected: " + this.deviceName + " (graphics family " + this.graphicsQueueFamilyIndex + ")");
      }
   }

   private int[] findQueueFamilies(VkPhysicalDevice vkPhysicalDevice, long time) {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         IntBuffer intBuffer = memoryStack.mallocInt(1);
         VK10.vkGetPhysicalDeviceQueueFamilyProperties(vkPhysicalDevice, intBuffer, null);
         org.lwjgl.vulkan.VkQueueFamilyProperties.Buffer buffer = VkQueueFamilyProperties.calloc(intBuffer.get(0), memoryStack);
         VK10.vkGetPhysicalDeviceQueueFamilyProperties(vkPhysicalDevice, intBuffer, buffer);
         int index = -1;
         int index2 = -1;

         for (int i = 0; i < intBuffer.get(0); i++) {
            if (index < 0 && (buffer.get(i).queueFlags() & 1) != 0) {
               index = i;
            }

            if (time != 0L && index2 < 0) {
               IntBuffer intBuffer2 = memoryStack.mallocInt(1);
               KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(vkPhysicalDevice, i, time, intBuffer2);
               if (intBuffer2.get(0) == 1) {
                  index2 = i;
               }
            }
         }

         return index >= 0 && (time == 0L || index2 >= 0) ? new int[]{index, index2} : null;
      }
   }

   private boolean supportsSwapchainExtension(VkPhysicalDevice vkPhysicalDevice) {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         IntBuffer intBuffer = memoryStack.mallocInt(1);
         int index = VK10.vkEnumerateDeviceExtensionProperties(vkPhysicalDevice, (ByteBuffer)null, intBuffer, null);
         if (index == 0 && intBuffer.get(0) != 0) {
            Buffer buffer = VkExtensionProperties.calloc(intBuffer.get(0), memoryStack);
            int index2 = VK10.vkEnumerateDeviceExtensionProperties(vkPhysicalDevice, (ByteBuffer)null, intBuffer, buffer);
            if (index2 != 0) {
               return false;
            }

            for (int i = 0; i < intBuffer.get(0); i++) {
               if ("VK_KHR_swapchain".equals(buffer.get(i).extensionNameString())) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      }
   }

   private void createLogicalDevice() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         ArrayList arrayList = new ArrayList();
         arrayList.add(this.graphicsQueueFamilyIndex);
         if (this.presentQueueFamilyIndex != this.graphicsQueueFamilyIndex) {
            arrayList.add(this.presentQueueFamilyIndex);
         }

         org.lwjgl.vulkan.VkDeviceQueueCreateInfo.Buffer buffer = VkDeviceQueueCreateInfo.calloc(arrayList.size(), memoryStack);

         for (int i = 0; i < arrayList.size(); i++) {
            VkDeviceQueueCreateInfo vkDeviceQueueCreateInfo = buffer.get(i);
            vkDeviceQueueCreateInfo.sType(2);
            vkDeviceQueueCreateInfo.queueFamilyIndex((Integer)arrayList.get(i));
            vkDeviceQueueCreateInfo.pQueuePriorities(memoryStack.floats(1.0F));
         }

         PointerBuffer pointerBuffer = memoryStack.mallocPointer(1);
         pointerBuffer.put(0, memoryStack.UTF8("VK_KHR_swapchain"));
         VkPhysicalDeviceFeatures vkPhysicalDeviceFeatures = VkPhysicalDeviceFeatures.calloc(memoryStack);
         VK10.vkGetPhysicalDeviceFeatures(this.physicalDevice, vkPhysicalDeviceFeatures);
         org.lwjgl.vulkan.VkPhysicalDeviceFeatures.Buffer buffer2 = VkPhysicalDeviceFeatures.calloc(1, memoryStack);
         buffer2.get(0).geometryShader(vkPhysicalDeviceFeatures.geometryShader());
         VkDeviceCreateInfo vkDeviceCreateInfo = VkDeviceCreateInfo.calloc(memoryStack);
         vkDeviceCreateInfo.sType(3);
         vkDeviceCreateInfo.pQueueCreateInfos(buffer);
         vkDeviceCreateInfo.ppEnabledExtensionNames(pointerBuffer);
         vkDeviceCreateInfo.pEnabledFeatures(buffer2.get(0));
         PointerBuffer pointerBuffer2 = memoryStack.mallocPointer(1);
         int index = VK10.vkCreateDevice(this.physicalDevice, vkDeviceCreateInfo, null, pointerBuffer2);
         if (index != 0) {
            throw new IllegalStateException("Failed to create Vulkan device: " + index);
         }

         this.device = new VkDevice(pointerBuffer2.get(0), this.physicalDevice, vkDeviceCreateInfo);
         PointerBuffer pointerBuffer3 = memoryStack.mallocPointer(1);
         VK10.vkGetDeviceQueue(this.device, this.graphicsQueueFamilyIndex, 0, pointerBuffer3);
         this.graphicsQueue = new VkQueue(pointerBuffer3.get(0), this.device);
         if (this.presentQueueFamilyIndex == this.graphicsQueueFamilyIndex) {
            this.presentQueue = this.graphicsQueue;
         } else {
            PointerBuffer pointerBuffer4 = memoryStack.mallocPointer(1);
            VK10.vkGetDeviceQueue(this.device, this.presentQueueFamilyIndex, 0, pointerBuffer4);
            this.presentQueue = new VkQueue(pointerBuffer4.get(0), this.device);
         }
      }
   }

   private void buildPresentation(long time) {
      this.swapchain = new VulkanSwapchain(this.instance, this.physicalDevice, this.device, this.graphicsQueueFamilyIndex, this.presentQueueFamilyIndex);
      if (time != 0L && this.swapchain.surface() == 0L) {
         this.swapchain.setSurface(time);
      }

      this.finishPresentation();
   }

   public void attachSurfaceFromHwnd(long time) {
      if (!this.pipelineReady && this.initialized && this.device != null && time != 0L) {
         if (this.swapchain == null) {
            this.swapchain = new VulkanSwapchain(this.instance, this.physicalDevice, this.device, this.graphicsQueueFamilyIndex, this.presentQueueFamilyIndex);
         }

         TiresLog.info("Attaching the Vulkan surface to HWND 0x" + Long.toHexString(time));
         this.swapchain.createSurfaceFromHwnd(time);
         this.finishPresentation();
      }
   }

   private void finishPresentation() {
      this.swapchain.create(this.width, this.height);
      this.vertexSpirV = ShaderCompiler.compileToSpirV(
         "#version 450\nlayout(location = 0) in vec2 inPos;\nvoid main() { gl_Position = vec4(inPos, 0.0, 1.0); }\n", true
      );
      this.fragmentSpirV = ShaderCompiler.compileToSpirV(
         "#version 450\nlayout(location = 0) out vec4 outColor;\nvoid main() { outColor = vec4(1.0, 0.25, 0.6, 1.0); }\n", false
      );
      this.pipeline = new VulkanPipeline(this.device);
      this.pipeline.createRenderPass(this.swapchain.format());
      this.pipeline.createGraphicsPipeline(this.vertexSpirV, this.fragmentSpirV);
      this.pipeline.createFramebuffers(this.swapchain);
      this.createCommandPool();
      this.createCommandBuffers();
      this.createSyncObjects();
      this.createVertexBuffer();
      this.pipelineReady = true;
      TiresLog.info(
         "Vulkan pipeline ready: " + this.swapchain.width() + "x" + this.swapchain.height() + ", " + this.swapchain.imageCount() + " swapchain images"
      );
   }

   private void createCommandPool() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkCommandPoolCreateInfo vkCommandPoolCreateInfo = VkCommandPoolCreateInfo.calloc(memoryStack);
         vkCommandPoolCreateInfo.sType(39);
         vkCommandPoolCreateInfo.flags(2);
         vkCommandPoolCreateInfo.queueFamilyIndex(this.graphicsQueueFamilyIndex);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index = VK10.vkCreateCommandPool(this.device, vkCommandPoolCreateInfo, null, longBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to create command pool: " + index);
         }

         this.commandPool = longBuffer.get(0);
      }
   }

   private void createCommandBuffers() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkCommandBufferAllocateInfo vkCommandBufferAllocateInfo = VkCommandBufferAllocateInfo.calloc(memoryStack);
         vkCommandBufferAllocateInfo.sType(40);
         vkCommandBufferAllocateInfo.commandPool(this.commandPool);
         vkCommandBufferAllocateInfo.level(0);
         vkCommandBufferAllocateInfo.commandBufferCount(2);
         PointerBuffer pointerBuffer = memoryStack.mallocPointer(2);
         int index = VK10.vkAllocateCommandBuffers(this.device, vkCommandBufferAllocateInfo, pointerBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to allocate command buffers: " + index);
         }

         this.commandBuffers.clear();

         for (int i = 0; i < 2; i++) {
            this.commandBuffers.add(new VkCommandBuffer(pointerBuffer.get(i), this.device));
         }
      }
   }

   private void createSyncObjects() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkSemaphoreCreateInfo vkSemaphoreCreateInfo = VkSemaphoreCreateInfo.calloc(memoryStack);
         vkSemaphoreCreateInfo.sType(9);
         VkFenceCreateInfo vkFenceCreateInfo = VkFenceCreateInfo.calloc(memoryStack);
         vkFenceCreateInfo.sType(8);
         vkFenceCreateInfo.flags(1);

         for (int i = 0; i < 2; i++) {
            LongBuffer longBuffer = memoryStack.mallocLong(1);
            int index = VK10.vkCreateSemaphore(this.device, vkSemaphoreCreateInfo, null, longBuffer);
            if (index != 0) {
               throw new IllegalStateException("Failed to create image semaphore: " + index);
            }

            this.imageAvailableSemaphores[i] = longBuffer.get(0);
            LongBuffer longBuffer2 = memoryStack.mallocLong(1);
            int index2 = VK10.vkCreateSemaphore(this.device, vkSemaphoreCreateInfo, null, longBuffer2);
            if (index2 != 0) {
               throw new IllegalStateException("Failed to create render semaphore: " + index2);
            }

            this.renderFinishedSemaphores[i] = longBuffer2.get(0);
            LongBuffer longBuffer3 = memoryStack.mallocLong(1);
            int index3 = VK10.vkCreateFence(this.device, vkFenceCreateInfo, null, longBuffer3);
            if (index3 != 0) {
               throw new IllegalStateException("Failed to create fence: " + index3);
            }

            this.inFlightFences[i] = longBuffer3.get(0);
         }
      }
   }

   private void createVertexBuffer() {
      float[] values = new float[]{-0.5F, -0.5F, 0.5F, -0.5F, 0.0F, 0.5F};
      long time = values.length * 4L;

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkBufferCreateInfo vkBufferCreateInfo = VkBufferCreateInfo.calloc(memoryStack);
         vkBufferCreateInfo.sType(12);
         vkBufferCreateInfo.size(time);
         vkBufferCreateInfo.usage(128);
         vkBufferCreateInfo.sharingMode(0);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index = VK10.vkCreateBuffer(this.device, vkBufferCreateInfo, null, longBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to create vertex buffer: " + index);
         }

         this.vertexBuffer = longBuffer.get(0);
         VkMemoryRequirements vkMemoryRequirements = VkMemoryRequirements.calloc(memoryStack);
         VK10.vkGetBufferMemoryRequirements(this.device, this.vertexBuffer, vkMemoryRequirements);
         int memoryType = this.findMemoryType(vkMemoryRequirements.memoryTypeBits(), 6);
         VkMemoryAllocateInfo vkMemoryAllocateInfo = VkMemoryAllocateInfo.calloc(memoryStack);
         vkMemoryAllocateInfo.sType(5);
         vkMemoryAllocateInfo.allocationSize(vkMemoryRequirements.size());
         vkMemoryAllocateInfo.memoryTypeIndex(memoryType);
         LongBuffer longBuffer2 = memoryStack.mallocLong(1);
         int index2 = VK10.vkAllocateMemory(this.device, vkMemoryAllocateInfo, null, longBuffer2);
         if (index2 != 0) {
            throw new IllegalStateException("Failed to allocate vertex buffer memory: " + index2);
         }

         this.vertexBufferMemory = longBuffer2.get(0);
         int index3 = VK10.vkBindBufferMemory(this.device, this.vertexBuffer, this.vertexBufferMemory, 0L);
         if (index3 != 0) {
            throw new IllegalStateException("Failed to bind vertex buffer memory: " + index3);
         }

         PointerBuffer pointerBuffer = memoryStack.mallocPointer(1);
         int index4 = VK10.vkMapMemory(this.device, this.vertexBufferMemory, 0L, time, 0, pointerBuffer);
         if (index4 != 0) {
            throw new IllegalStateException("Failed to map vertex buffer memory: " + index4);
         }

         ByteBuffer byteBuffer = MemoryUtil.memByteBuffer(pointerBuffer.get(0), (int)time);
         byteBuffer.asFloatBuffer().put(values);
         VK10.vkUnmapMemory(this.device, this.vertexBufferMemory);
      }
   }

   private int findMemoryType(int index, int index2) {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkPhysicalDeviceMemoryProperties vkPhysicalDeviceMemoryProperties = VkPhysicalDeviceMemoryProperties.calloc(memoryStack);
         VK10.vkGetPhysicalDeviceMemoryProperties(this.physicalDevice, vkPhysicalDeviceMemoryProperties);

         for (int i = 0; i < vkPhysicalDeviceMemoryProperties.memoryTypeCount(); i++) {
            if ((index & 1 << i) != 0 && (vkPhysicalDeviceMemoryProperties.memoryTypes(i).propertyFlags() & index2) == index2) {
               return i;
            }
         }

         throw new IllegalStateException("Failed to find suitable memory type");
      }
   }

   @Override
   public void beginFrame() {
      if (this.pipelineReady && this.width > 0 && this.height > 0) {
         try (MemoryStack memoryStack = MemoryStack.stackPush()) {
            LongBuffer longBuffer = memoryStack.longs(this.inFlightFences[this.currentFrame]);
            VK10.vkWaitForFences(this.device, longBuffer, true, Long.MAX_VALUE);
            IntBuffer intBuffer = memoryStack.mallocInt(1);
            int index = KHRSwapchain.vkAcquireNextImageKHR(
               this.device, this.swapchain.swapchain(), Long.MAX_VALUE, this.imageAvailableSemaphores[this.currentFrame], 0L, intBuffer
            );
            if (index == -1000001004) {
               this.recreateSwapchain();
               return;
            }

            if (index != 0 && index != 1000001003) {
               throw new IllegalStateException("Failed to acquire swapchain image: " + index);
            }

            if (index == 1000001003) {
               this.swapchainNeedsRecreate = true;
            }

            this.currentImageIndex = intBuffer.get(0);
            VK10.vkResetFences(this.device, longBuffer);
            VkCommandBuffer vkCommandBuffer = this.commandBuffers.get(this.currentFrame);
            VK10.vkResetCommandBuffer(vkCommandBuffer, 0);
            VkCommandBufferBeginInfo vkCommandBufferBeginInfo = VkCommandBufferBeginInfo.calloc(memoryStack);
            vkCommandBufferBeginInfo.sType(42);
            vkCommandBufferBeginInfo.flags(1);
            int index2 = VK10.vkBeginCommandBuffer(vkCommandBuffer, vkCommandBufferBeginInfo);
            if (index2 != 0) {
               throw new IllegalStateException("Failed to begin command buffer: " + index2);
            }

            VkRenderPassBeginInfo vkRenderPassBeginInfo = VkRenderPassBeginInfo.calloc(memoryStack);
            vkRenderPassBeginInfo.sType(43);
            vkRenderPassBeginInfo.renderPass(this.pipeline.renderPass());
            vkRenderPassBeginInfo.framebuffer(this.pipeline.framebuffer(this.currentImageIndex));
            vkRenderPassBeginInfo.renderArea().offset().x(0);
            vkRenderPassBeginInfo.renderArea().offset().y(0);
            vkRenderPassBeginInfo.renderArea().extent().width(this.swapchain.width());
            vkRenderPassBeginInfo.renderArea().extent().height(this.swapchain.height());
            org.lwjgl.vulkan.VkClearValue.Buffer buffer2 = VkClearValue.calloc(1, memoryStack);
            VkClearColorValue vkClearColorValue = buffer2.get(0).color();
            vkClearColorValue.float32(0, this.clearColorValues[0]);
            vkClearColorValue.float32(1, this.clearColorValues[1]);
            vkClearColorValue.float32(2, this.clearColorValues[2]);
            vkClearColorValue.float32(3, this.clearColorValues[3]);
            vkRenderPassBeginInfo.pClearValues(buffer2);
            VK10.vkCmdBeginRenderPass(vkCommandBuffer, vkRenderPassBeginInfo, 0);
            org.lwjgl.vulkan.VkViewport.Buffer buffer3 = VkViewport.calloc(1, memoryStack);
            VkViewport vkViewport = buffer3.get(0);
            vkViewport.x(0.0F);
            vkViewport.y(0.0F);
            vkViewport.width(this.swapchain.width());
            vkViewport.height(this.swapchain.height());
            vkViewport.minDepth(0.0F);
            vkViewport.maxDepth(1.0F);
            VK10.vkCmdSetViewport(vkCommandBuffer, 0, buffer3);
            org.lwjgl.vulkan.VkRect2D.Buffer buffer4 = VkRect2D.calloc(1, memoryStack);
            buffer4.get(0).offset().x(0);
            buffer4.get(0).offset().y(0);
            buffer4.get(0).extent().width(this.swapchain.width());
            buffer4.get(0).extent().height(this.swapchain.height());
            VK10.vkCmdSetScissor(vkCommandBuffer, 0, buffer4);
            VK10.vkCmdBindPipeline(vkCommandBuffer, 0, this.pipeline.graphicsPipeline());
            if (this.vertexBuffer != 0L) {
               VK10.vkCmdBindVertexBuffers(vkCommandBuffer, 0, memoryStack.longs(this.vertexBuffer), memoryStack.longs(0L));
            }

            this.frameActive = true;
            this.frameRecorded = false;
         }
      }
   }

   @Override
   public void endFrame() {
      if (this.frameActive) {
         VkCommandBuffer vkCommandBuffer = this.commandBuffers.get(this.currentFrame);
         VK10.vkCmdDraw(vkCommandBuffer, 3, 1, 0, 0);
         VK10.vkCmdEndRenderPass(vkCommandBuffer);
         int index = VK10.vkEndCommandBuffer(vkCommandBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to end command buffer: " + index);
         }

         this.frameRecorded = true;
         this.frameActive = false;
      }
   }

   @Override
   public void present() {
      if (this.frameRecorded) {
         try (MemoryStack memoryStack = MemoryStack.stackPush()) {
            VkCommandBuffer vkCommandBuffer = this.commandBuffers.get(this.currentFrame);
            LongBuffer longBuffer = memoryStack.longs(this.imageAvailableSemaphores[this.currentFrame]);
            IntBuffer intBuffer = memoryStack.ints(1024);
            PointerBuffer pointerBuffer = memoryStack.mallocPointer(1);
            pointerBuffer.put(0, vkCommandBuffer.address());
            LongBuffer longBuffer2 = memoryStack.longs(this.renderFinishedSemaphores[this.currentFrame]);
            org.lwjgl.vulkan.VkSubmitInfo.Buffer buffer2 = VkSubmitInfo.calloc(1, memoryStack);
            VkSubmitInfo vkSubmitInfo = buffer2.get(0);
            vkSubmitInfo.sType(4);
            vkSubmitInfo.pWaitSemaphores(longBuffer);
            vkSubmitInfo.pWaitDstStageMask(intBuffer);
            vkSubmitInfo.pCommandBuffers(pointerBuffer);
            vkSubmitInfo.pSignalSemaphores(longBuffer2);
            int index = VK10.vkQueueSubmit(this.graphicsQueue, buffer2, this.inFlightFences[this.currentFrame]);
            if (index != 0) {
               throw new IllegalStateException("Failed to submit command buffer: " + index);
            }

            VkPresentInfoKHR vkPresentInfoKHR = VkPresentInfoKHR.calloc(memoryStack);
            vkPresentInfoKHR.sType(1000001001);
            vkPresentInfoKHR.pWaitSemaphores(longBuffer2);
            LongBuffer longBuffer3 = memoryStack.longs(this.swapchain.swapchain());
            vkPresentInfoKHR.pSwapchains(longBuffer3);
            vkPresentInfoKHR.pImageIndices(memoryStack.ints(this.currentImageIndex));
            int index2 = KHRSwapchain.vkQueuePresentKHR(this.presentQueue, vkPresentInfoKHR);
            if (index2 != -1000001004 && index2 != 1000001003) {
               if (index2 != 0) {
                  throw new IllegalStateException("Failed to present swapchain image: " + index2);
               }
            } else {
               this.swapchainNeedsRecreate = true;
            }

            this.frameRecorded = false;
            this.framesRendered++;
            if (this.framesRendered % 3600L == 0L) {
               TiresLog.info("Vulkan presented " + this.framesRendered + " frames");
            }

            this.currentFrame = (this.currentFrame + 1) % 2;
            if (this.swapchainNeedsRecreate) {
               this.swapchainNeedsRecreate = false;
               this.recreateSwapchain();
            }
         }
      }
   }

   @Override
   public long framesRendered() {
      return this.framesRendered;
   }

   public String deviceName() {
      return this.deviceName;
   }

   private void recreateSwapchain() {
      if (this.pipelineReady && this.device != null && this.width > 0 && this.height > 0) {
         VK10.vkDeviceWaitIdle(this.device);
         int index = this.swapchain.format();
         this.swapchain.create(this.width, this.height);
         if (this.swapchain.format() != index && this.vertexSpirV != null && this.fragmentSpirV != null) {
            this.pipeline.createRenderPass(this.swapchain.format());
            this.pipeline.createGraphicsPipeline(this.vertexSpirV, this.fragmentSpirV);
         }

         this.pipeline.createFramebuffers(this.swapchain);
         TiresLog.info("Vulkan swapchain recreated: " + this.swapchain.width() + "x" + this.swapchain.height());
      }
   }

   @Override
   public void resize(int index, int index2) {
      this.width = index;
      this.height = index2;
      if (this.pipelineReady && index > 0 && index2 > 0) {
         this.recreateSwapchain();
      }
   }

   @Override
   public void clearColor(float value, float value2, float value3, float value4) {
      this.clearColorValues[0] = value;
      this.clearColorValues[1] = value2;
      this.clearColorValues[2] = value3;
      this.clearColorValues[3] = value4;
   }

   @Override
   public void shutdown() {
      if (this.device != null) {
         try {
            VK10.vkDeviceWaitIdle(this.device);
         } catch (Throwable exception) {
         }
      }

      if (this.device != null) {
         if (this.vertexBuffer != 0L) {
            VK10.vkDestroyBuffer(this.device, this.vertexBuffer, null);
            this.vertexBuffer = 0L;
         }

         if (this.vertexBufferMemory != 0L) {
            VK10.vkFreeMemory(this.device, this.vertexBufferMemory, null);
            this.vertexBufferMemory = 0L;
         }

         for (int i = 0; i < 2; i++) {
            if (this.imageAvailableSemaphores[i] != 0L) {
               VK10.vkDestroySemaphore(this.device, this.imageAvailableSemaphores[i], null);
               this.imageAvailableSemaphores[i] = 0L;
            }

            if (this.renderFinishedSemaphores[i] != 0L) {
               VK10.vkDestroySemaphore(this.device, this.renderFinishedSemaphores[i], null);
               this.renderFinishedSemaphores[i] = 0L;
            }

            if (this.inFlightFences[i] != 0L) {
               VK10.vkDestroyFence(this.device, this.inFlightFences[i], null);
               this.inFlightFences[i] = 0L;
            }
         }

         if (this.commandPool != 0L) {
            VK10.vkDestroyCommandPool(this.device, this.commandPool, null);
            this.commandPool = 0L;
         }
      }

      this.commandBuffers.clear();
      if (this.pipeline != null) {
         if (this.device != null) {
            this.pipeline.destroy();
         }

         this.pipeline = null;
      }

      if (this.swapchain != null) {
         if (this.device != null) {
            this.swapchain.destroy();
         }

         this.swapchain = null;
      }

      if (this.device != null) {
         VK10.vkDestroyDevice(this.device, null);
         this.device = null;
      }

      if (this.instance != null) {
         VK10.vkDestroyInstance(this.instance, null);
         this.instance = null;
      }

      this.physicalDevice = null;
      this.graphicsQueue = null;
      this.presentQueue = null;
      this.vertexSpirV = null;
      this.fragmentSpirV = null;
      this.pipelineReady = false;
      this.frameActive = false;
      this.frameRecorded = false;
      this.swapchainNeedsRecreate = false;
      this.initialized = false;
   }

   public int width() {
      return this.width;
   }

   public int height() {
      return this.height;
   }

   public boolean initialized() {
      return this.initialized;
   }

   public boolean pipelineReady() {
      return this.pipelineReady;
   }

   public VkDevice device() {
      return this.device;
   }
}
