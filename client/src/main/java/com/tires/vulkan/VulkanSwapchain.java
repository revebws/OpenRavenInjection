package com.tires.vulkan;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSurface;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.KHRWin32Surface;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkExtent2D;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;
import org.lwjgl.vulkan.VkWin32SurfaceCreateInfoKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR.Buffer;

public final class VulkanSwapchain {
   private final VkInstance instance;
   private final VkPhysicalDevice physicalDevice;
   private final VkDevice device;
   private final int graphicsFamily;
   private final int presentFamily;
   private long surface;
   private long swapchain;
   private final List<Long> images = new ArrayList<>();
   private final List<Long> imageViews = new ArrayList<>();
   private int format;
   private int width;
   private int height;

   public VulkanSwapchain(VkInstance vkInstance, VkPhysicalDevice vkPhysicalDevice, VkDevice vkDevice, int index, int index2) {
      this.instance = vkInstance;
      this.physicalDevice = vkPhysicalDevice;
      this.device = vkDevice;
      this.graphicsFamily = index;
      this.presentFamily = index2;
   }

   public long createSurfaceFromHwnd(long time) {
      if (this.surface != 0L) {
         return this.surface;
      }

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkWin32SurfaceCreateInfoKHR vkWin32SurfaceCreateInfoKHR = VkWin32SurfaceCreateInfoKHR.calloc(memoryStack);
         vkWin32SurfaceCreateInfoKHR.sType(1000009000);
         vkWin32SurfaceCreateInfoKHR.hinstance(0L);
         vkWin32SurfaceCreateInfoKHR.hwnd(time);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index = KHRWin32Surface.vkCreateWin32SurfaceKHR(this.instance, vkWin32SurfaceCreateInfoKHR, null, longBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to create Win32 surface: " + index);
         }

         this.surface = longBuffer.get(0);
         return this.surface;
      }
   }

   public void setSurface(long time) {
      if (this.surface == 0L) {
         this.surface = time;
      }
   }

   public long surface() {
      return this.surface;
   }

   public long swapchain() {
      return this.swapchain;
   }

   public int format() {
      return this.format;
   }

   public int width() {
      return this.width;
   }

   public int height() {
      return this.height;
   }

   public int imageCount() {
      return this.images.size();
   }

   public long imageView(int index) {
      return this.imageViews.get(index);
   }

   public void create(int index, int index2) {
      if (this.surface == 0L) {
         throw new IllegalStateException("Cannot create swapchain without a surface");
      }

      index = Math.max(1, index);
      index2 = Math.max(1, index2);
      this.destroyImageViews();

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         VkSurfaceCapabilitiesKHR vkSurfaceCapabilitiesKHR = VkSurfaceCapabilitiesKHR.calloc(memoryStack);
         int index3 = KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(this.physicalDevice, this.surface, vkSurfaceCapabilitiesKHR);
         if (index3 != 0) {
            throw new IllegalStateException("Failed to get surface capabilities: " + index3);
         }

         IntBuffer intBuffer = memoryStack.mallocInt(1);
         int index4 = KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(this.physicalDevice, this.surface, intBuffer, null);
         if (index4 != 0 || intBuffer.get(0) == 0) {
            throw new IllegalStateException("Failed to enumerate surface formats: " + index4);
         }

         Buffer buffer = VkSurfaceFormatKHR.calloc(intBuffer.get(0), memoryStack);
         int index5 = KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(this.physicalDevice, this.surface, intBuffer, buffer);
         if (index5 != 0) {
            throw new IllegalStateException("Failed to get surface formats: " + index5);
         }

         int index6 = buffer.get(0).format();
         int index7 = buffer.get(0).colorSpace();

         for (int i = 0; i < buffer.capacity(); i++) {
            int index8 = buffer.get(i).format();
            if (index8 == 44 || index8 == 37) {
               index6 = index8;
               index7 = buffer.get(i).colorSpace();
               break;
            }
         }

         this.format = index6;
         IntBuffer intBuffer2 = memoryStack.mallocInt(1);
         int index9 = KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(this.physicalDevice, this.surface, intBuffer2, null);
         if (index9 != 0 || intBuffer2.get(0) == 0) {
            throw new IllegalStateException("Failed to enumerate present modes: " + index9);
         }

         IntBuffer intBuffer3 = memoryStack.mallocInt(intBuffer2.get(0));
         int index10 = KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(this.physicalDevice, this.surface, intBuffer2, intBuffer3);
         if (index10 != 0) {
            throw new IllegalStateException("Failed to get present modes: " + index10);
         }

         byte byteValue = 2;

         for (int j = 0; j < intBuffer3.capacity(); j++) {
            if (intBuffer3.get(j) == 1) {
               byteValue = 1;
               break;
            }
         }

         VkExtent2D vkExtent2D = vkSurfaceCapabilitiesKHR.currentExtent();
         int index11;
         int index12;
         if (vkExtent2D.width() != -1) {
            index11 = vkExtent2D.width();
            index12 = vkExtent2D.height();
         } else {
            index11 = Math.max(vkSurfaceCapabilitiesKHR.minImageExtent().width(), Math.min(vkSurfaceCapabilitiesKHR.maxImageExtent().width(), index));
            index12 = Math.max(vkSurfaceCapabilitiesKHR.minImageExtent().height(), Math.min(vkSurfaceCapabilitiesKHR.maxImageExtent().height(), index2));
         }

         this.width = index11;
         this.height = index12;
         int index13 = vkSurfaceCapabilitiesKHR.minImageCount() + 1;
         if (vkSurfaceCapabilitiesKHR.maxImageCount() > 0 && index13 > vkSurfaceCapabilitiesKHR.maxImageCount()) {
            index13 = vkSurfaceCapabilitiesKHR.maxImageCount();
         }

         VkSwapchainCreateInfoKHR vkSwapchainCreateInfoKHR = VkSwapchainCreateInfoKHR.calloc(memoryStack);
         vkSwapchainCreateInfoKHR.sType(1000001000);
         vkSwapchainCreateInfoKHR.surface(this.surface);
         vkSwapchainCreateInfoKHR.minImageCount(index13);
         vkSwapchainCreateInfoKHR.imageFormat(index6);
         vkSwapchainCreateInfoKHR.imageColorSpace(index7);
         vkSwapchainCreateInfoKHR.imageExtent(VkExtent2D.calloc(memoryStack).width(index11).height(index12));
         vkSwapchainCreateInfoKHR.imageArrayLayers(1);
         vkSwapchainCreateInfoKHR.imageUsage(16);
         if (this.graphicsFamily != this.presentFamily) {
            vkSwapchainCreateInfoKHR.imageSharingMode(1);
            IntBuffer intBuffer4 = memoryStack.ints(this.graphicsFamily, this.presentFamily);
            vkSwapchainCreateInfoKHR.pQueueFamilyIndices(intBuffer4);
         } else {
            vkSwapchainCreateInfoKHR.imageSharingMode(0);
         }

         vkSwapchainCreateInfoKHR.preTransform(vkSurfaceCapabilitiesKHR.currentTransform());
         vkSwapchainCreateInfoKHR.compositeAlpha(1);
         vkSwapchainCreateInfoKHR.presentMode(byteValue);
         vkSwapchainCreateInfoKHR.clipped(true);
         vkSwapchainCreateInfoKHR.oldSwapchain(this.swapchain);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index14 = KHRSwapchain.vkCreateSwapchainKHR(this.device, vkSwapchainCreateInfoKHR, null, longBuffer);
         if (index14 != 0) {
            throw new IllegalStateException("Failed to create swapchain: " + index14);
         }

         long swapchain2 = this.swapchain;
         this.swapchain = longBuffer.get(0);
         if (swapchain2 != 0L) {
            KHRSwapchain.vkDestroySwapchainKHR(this.device, swapchain2, null);
         }

         IntBuffer intBuffer5 = memoryStack.mallocInt(1);
         int index15 = KHRSwapchain.vkGetSwapchainImagesKHR(this.device, this.swapchain, intBuffer5, null);
         if (index15 != 0) {
            throw new IllegalStateException("Failed to get swapchain image count: " + index15);
         }

         int index16 = intBuffer5.get(0);
         LongBuffer longBuffer2 = memoryStack.mallocLong(index16);
         int index17 = KHRSwapchain.vkGetSwapchainImagesKHR(this.device, this.swapchain, intBuffer5, longBuffer2);
         if (index17 != 0) {
            throw new IllegalStateException("Failed to get swapchain images: " + index17);
         }

         this.images.clear();

         for (int k = 0; k < index16; k++) {
            this.images.add(longBuffer2.get(k));
         }

         this.createImageViews();
      }
   }

   private void destroyImageViews() {
      for (long time : this.imageViews) {
         if (time != 0L) {
            VK10.vkDestroyImageView(this.device, time, null);
         }
      }

      this.imageViews.clear();
   }

   private void createImageViews() {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         this.destroyImageViews();

         for (long time : this.images) {
            VkImageViewCreateInfo vkImageViewCreateInfo = VkImageViewCreateInfo.calloc(memoryStack);
            vkImageViewCreateInfo.sType(15);
            vkImageViewCreateInfo.image(time);
            vkImageViewCreateInfo.viewType(1);
            vkImageViewCreateInfo.format(this.format);
            vkImageViewCreateInfo.subresourceRange().aspectMask(1);
            vkImageViewCreateInfo.subresourceRange().baseMipLevel(0);
            vkImageViewCreateInfo.subresourceRange().levelCount(1);
            vkImageViewCreateInfo.subresourceRange().baseArrayLayer(0);
            vkImageViewCreateInfo.subresourceRange().layerCount(1);
            LongBuffer longBuffer = memoryStack.mallocLong(1);
            int index = VK10.vkCreateImageView(this.device, vkImageViewCreateInfo, null, longBuffer);
            if (index != 0) {
               throw new IllegalStateException("Failed to create image view: " + index);
            }

            this.imageViews.add(longBuffer.get(0));
         }
      }
   }

   public void destroy() {
      this.destroyImageViews();
      this.images.clear();
      if (this.swapchain != 0L) {
         KHRSwapchain.vkDestroySwapchainKHR(this.device, this.swapchain, null);
         this.swapchain = 0L;
      }

      if (this.surface != 0L) {
         KHRSurface.vkDestroySurfaceKHR(this.instance, this.surface, null);
         this.surface = 0L;
      }
   }
}
