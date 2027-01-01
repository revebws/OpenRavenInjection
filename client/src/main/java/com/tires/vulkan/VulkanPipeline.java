package com.tires.vulkan;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkAttachmentDescription;
import org.lwjgl.vulkan.VkAttachmentReference;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkRenderPassCreateInfo;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkSubpassDependency;
import org.lwjgl.vulkan.VkSubpassDescription;
import org.lwjgl.vulkan.VkVertexInputAttributeDescription;
import org.lwjgl.vulkan.VkVertexInputBindingDescription;
import org.lwjgl.vulkan.VkViewport;
import org.lwjgl.vulkan.VkAttachmentDescription.Buffer;

public final class VulkanPipeline {
   private final VkDevice device;
   private long renderPass;
   private long pipelineLayout;
   private long graphicsPipeline;
   private int format;
   private final List<Long> framebuffers = new ArrayList<>();

   public VulkanPipeline(VkDevice vkDevice) {
      this.device = vkDevice;
   }

   public long renderPass() {
      return this.renderPass;
   }

   public long graphicsPipeline() {
      return this.graphicsPipeline;
   }

   public int format() {
      return this.format;
   }

   public long framebuffer(int index) {
      return this.framebuffers.get(index);
   }

   public void createRenderPass(int index) {
      if (this.renderPass != 0L) {
         VK10.vkDestroyRenderPass(this.device, this.renderPass, null);
         this.renderPass = 0L;
      }

      this.format = index;

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         Buffer buffer = VkAttachmentDescription.calloc(1, memoryStack);
         VkAttachmentDescription vkAttachmentDescription = buffer.get(0);
         vkAttachmentDescription.format(index);
         vkAttachmentDescription.samples(1);
         vkAttachmentDescription.loadOp(1);
         vkAttachmentDescription.storeOp(0);
         vkAttachmentDescription.stencilLoadOp(2);
         vkAttachmentDescription.stencilStoreOp(1);
         vkAttachmentDescription.initialLayout(0);
         vkAttachmentDescription.finalLayout(1000001002);
         org.lwjgl.vulkan.VkAttachmentReference.Buffer buffer2 = VkAttachmentReference.calloc(1, memoryStack);
         buffer2.get(0).attachment(0);
         buffer2.get(0).layout(2);
         org.lwjgl.vulkan.VkSubpassDescription.Buffer buffer3 = VkSubpassDescription.calloc(1, memoryStack);
         VkSubpassDescription vkSubpassDescription = buffer3.get(0);
         vkSubpassDescription.pipelineBindPoint(0);
         vkSubpassDescription.colorAttachmentCount(1);
         vkSubpassDescription.pColorAttachments(buffer2);
         org.lwjgl.vulkan.VkSubpassDependency.Buffer buffer4 = VkSubpassDependency.calloc(1, memoryStack);
         VkSubpassDependency vkSubpassDependency = buffer4.get(0);
         vkSubpassDependency.srcSubpass(-1);
         vkSubpassDependency.dstSubpass(0);
         vkSubpassDependency.srcStageMask(1024);
         vkSubpassDependency.srcAccessMask(0);
         vkSubpassDependency.dstStageMask(1024);
         vkSubpassDependency.dstAccessMask(256);
         VkRenderPassCreateInfo vkRenderPassCreateInfo = VkRenderPassCreateInfo.calloc(memoryStack);
         vkRenderPassCreateInfo.sType(38);
         vkRenderPassCreateInfo.pAttachments(buffer);
         vkRenderPassCreateInfo.pSubpasses(buffer3);
         vkRenderPassCreateInfo.pDependencies(buffer4);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index2 = VK10.vkCreateRenderPass(this.device, vkRenderPassCreateInfo, null, longBuffer);
         if (index2 != 0) {
            throw new IllegalStateException("Failed to create render pass: " + index2);
         }

         this.renderPass = longBuffer.get(0);
      }
   }

   public void createGraphicsPipeline(byte[] bytes, byte[] bytes2) {
      if (this.graphicsPipeline != 0L) {
         VK10.vkDestroyPipeline(this.device, this.graphicsPipeline, null);
         this.graphicsPipeline = 0L;
      }

      if (this.pipelineLayout != 0L) {
         VK10.vkDestroyPipelineLayout(this.device, this.pipelineLayout, null);
         this.pipelineLayout = 0L;
      }

      long shaderModule = this.createShaderModule(bytes);

      long time;
      try {
         time = this.createShaderModule(bytes2);
      } catch (RuntimeException | Error exception) {
         VK10.vkDestroyShaderModule(this.device, shaderModule, null);
         throw exception;
      }

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo.Buffer buffer = VkPipelineShaderStageCreateInfo.calloc(2, memoryStack);
         VkPipelineShaderStageCreateInfo vkPipelineShaderStageCreateInfo = buffer.get(0);
         vkPipelineShaderStageCreateInfo.sType(18);
         vkPipelineShaderStageCreateInfo.stage(1);
         vkPipelineShaderStageCreateInfo.module(shaderModule);
         vkPipelineShaderStageCreateInfo.pName(memoryStack.UTF8("main"));
         VkPipelineShaderStageCreateInfo vkPipelineShaderStageCreateInfo2 = buffer.get(1);
         vkPipelineShaderStageCreateInfo2.sType(18);
         vkPipelineShaderStageCreateInfo2.stage(16);
         vkPipelineShaderStageCreateInfo2.module(time);
         vkPipelineShaderStageCreateInfo2.pName(memoryStack.UTF8("main"));
         org.lwjgl.vulkan.VkVertexInputBindingDescription.Buffer buffer2 = VkVertexInputBindingDescription.calloc(1, memoryStack);
         buffer2.get(0).binding(0);
         buffer2.get(0).stride(8);
         buffer2.get(0).inputRate(0);
         org.lwjgl.vulkan.VkVertexInputAttributeDescription.Buffer buffer3 = VkVertexInputAttributeDescription.calloc(1, memoryStack);
         buffer3.get(0).location(0);
         buffer3.get(0).binding(0);
         buffer3.get(0).format(103);
         buffer3.get(0).offset(0);
         VkPipelineVertexInputStateCreateInfo vkPipelineVertexInputStateCreateInfo = VkPipelineVertexInputStateCreateInfo.calloc(memoryStack);
         vkPipelineVertexInputStateCreateInfo.sType(19);
         vkPipelineVertexInputStateCreateInfo.pVertexBindingDescriptions(buffer2);
         vkPipelineVertexInputStateCreateInfo.pVertexAttributeDescriptions(buffer3);
         VkPipelineInputAssemblyStateCreateInfo vkPipelineInputAssemblyStateCreateInfo = VkPipelineInputAssemblyStateCreateInfo.calloc(memoryStack);
         vkPipelineInputAssemblyStateCreateInfo.sType(20);
         vkPipelineInputAssemblyStateCreateInfo.topology(3);
         vkPipelineInputAssemblyStateCreateInfo.primitiveRestartEnable(false);
         org.lwjgl.vulkan.VkViewport.Buffer buffer4 = VkViewport.calloc(1, memoryStack);
         buffer4.get(0).x(0.0F);
         buffer4.get(0).y(0.0F);
         buffer4.get(0).width(1.0F);
         buffer4.get(0).height(1.0F);
         buffer4.get(0).minDepth(0.0F);
         buffer4.get(0).maxDepth(1.0F);
         org.lwjgl.vulkan.VkRect2D.Buffer buffer5 = VkRect2D.calloc(1, memoryStack);
         buffer5.get(0).offset().x(0);
         buffer5.get(0).offset().y(0);
         buffer5.get(0).extent().width(1);
         buffer5.get(0).extent().height(1);
         VkPipelineViewportStateCreateInfo vkPipelineViewportStateCreateInfo = VkPipelineViewportStateCreateInfo.calloc(memoryStack);
         vkPipelineViewportStateCreateInfo.sType(22);
         vkPipelineViewportStateCreateInfo.viewportCount(1);
         vkPipelineViewportStateCreateInfo.pViewports(buffer4);
         vkPipelineViewportStateCreateInfo.scissorCount(1);
         vkPipelineViewportStateCreateInfo.pScissors(buffer5);
         VkPipelineRasterizationStateCreateInfo vkPipelineRasterizationStateCreateInfo = VkPipelineRasterizationStateCreateInfo.calloc(memoryStack);
         vkPipelineRasterizationStateCreateInfo.sType(23);
         vkPipelineRasterizationStateCreateInfo.depthClampEnable(false);
         vkPipelineRasterizationStateCreateInfo.rasterizerDiscardEnable(false);
         vkPipelineRasterizationStateCreateInfo.polygonMode(0);
         vkPipelineRasterizationStateCreateInfo.lineWidth(1.0F);
         vkPipelineRasterizationStateCreateInfo.cullMode(0);
         vkPipelineRasterizationStateCreateInfo.frontFace(0);
         vkPipelineRasterizationStateCreateInfo.depthBiasEnable(false);
         VkPipelineMultisampleStateCreateInfo vkPipelineMultisampleStateCreateInfo = VkPipelineMultisampleStateCreateInfo.calloc(memoryStack);
         vkPipelineMultisampleStateCreateInfo.sType(24);
         vkPipelineMultisampleStateCreateInfo.sampleShadingEnable(false);
         vkPipelineMultisampleStateCreateInfo.rasterizationSamples(1);
         VkPipelineDepthStencilStateCreateInfo vkPipelineDepthStencilStateCreateInfo = VkPipelineDepthStencilStateCreateInfo.calloc(memoryStack);
         vkPipelineDepthStencilStateCreateInfo.sType(25);
         vkPipelineDepthStencilStateCreateInfo.depthTestEnable(false);
         vkPipelineDepthStencilStateCreateInfo.depthWriteEnable(false);
         vkPipelineDepthStencilStateCreateInfo.depthCompareOp(7);
         vkPipelineDepthStencilStateCreateInfo.depthBoundsTestEnable(false);
         vkPipelineDepthStencilStateCreateInfo.stencilTestEnable(false);
         org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState.Buffer buffer6 = VkPipelineColorBlendAttachmentState.calloc(1, memoryStack);
         VkPipelineColorBlendAttachmentState vkPipelineColorBlendAttachmentState = buffer6.get(0);
         vkPipelineColorBlendAttachmentState.blendEnable(true);
         vkPipelineColorBlendAttachmentState.srcColorBlendFactor(6);
         vkPipelineColorBlendAttachmentState.dstColorBlendFactor(7);
         vkPipelineColorBlendAttachmentState.colorBlendOp(0);
         vkPipelineColorBlendAttachmentState.srcAlphaBlendFactor(1);
         vkPipelineColorBlendAttachmentState.dstAlphaBlendFactor(0);
         vkPipelineColorBlendAttachmentState.alphaBlendOp(0);
         vkPipelineColorBlendAttachmentState.colorWriteMask(15);
         VkPipelineColorBlendStateCreateInfo vkPipelineColorBlendStateCreateInfo = VkPipelineColorBlendStateCreateInfo.calloc(memoryStack);
         vkPipelineColorBlendStateCreateInfo.sType(26);
         vkPipelineColorBlendStateCreateInfo.logicOpEnable(false);
         vkPipelineColorBlendStateCreateInfo.logicOp(3);
         vkPipelineColorBlendStateCreateInfo.pAttachments(buffer6);
         vkPipelineColorBlendStateCreateInfo.blendConstants().put(new float[]{0.0F, 0.0F, 0.0F, 0.0F});
         VkPipelineDynamicStateCreateInfo vkPipelineDynamicStateCreateInfo = VkPipelineDynamicStateCreateInfo.calloc(memoryStack);
         vkPipelineDynamicStateCreateInfo.sType(27);
         vkPipelineDynamicStateCreateInfo.pDynamicStates(memoryStack.ints(0, 1));
         VkPipelineLayoutCreateInfo vkPipelineLayoutCreateInfo = VkPipelineLayoutCreateInfo.calloc(memoryStack);
         vkPipelineLayoutCreateInfo.sType(30);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index = VK10.vkCreatePipelineLayout(this.device, vkPipelineLayoutCreateInfo, null, longBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to create pipeline layout: " + index);
         }

         this.pipelineLayout = longBuffer.get(0);
         org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo.Buffer buffer7 = VkGraphicsPipelineCreateInfo.calloc(1, memoryStack);
         VkGraphicsPipelineCreateInfo vkGraphicsPipelineCreateInfo = buffer7.get(0);
         vkGraphicsPipelineCreateInfo.sType(28);
         vkGraphicsPipelineCreateInfo.pStages(buffer);
         vkGraphicsPipelineCreateInfo.pVertexInputState(vkPipelineVertexInputStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pInputAssemblyState(vkPipelineInputAssemblyStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pViewportState(vkPipelineViewportStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pRasterizationState(vkPipelineRasterizationStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pMultisampleState(vkPipelineMultisampleStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pDepthStencilState(vkPipelineDepthStencilStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pColorBlendState(vkPipelineColorBlendStateCreateInfo);
         vkGraphicsPipelineCreateInfo.pDynamicState(vkPipelineDynamicStateCreateInfo);
         vkGraphicsPipelineCreateInfo.layout(this.pipelineLayout);
         vkGraphicsPipelineCreateInfo.renderPass(this.renderPass);
         vkGraphicsPipelineCreateInfo.subpass(0);
         vkGraphicsPipelineCreateInfo.basePipelineHandle(0L);
         LongBuffer longBuffer2 = memoryStack.mallocLong(1);
         int index2 = VK10.vkCreateGraphicsPipelines(this.device, 0L, buffer7, null, longBuffer2);
         if (index2 != 0) {
            throw new IllegalStateException("Failed to create graphics pipeline: " + index2);
         }

         this.graphicsPipeline = longBuffer2.get(0);
      } finally {
         VK10.vkDestroyShaderModule(this.device, time, null);
         VK10.vkDestroyShaderModule(this.device, shaderModule, null);
      }
   }

   private long createShaderModule(byte[] bytes) {
      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         ByteBuffer byteBuffer = memoryStack.malloc(bytes.length);
         ByteBuffer byteBuffer2 = (ByteBuffer)((java.nio.Buffer)byteBuffer.put(bytes)).flip();
         VkShaderModuleCreateInfo vkShaderModuleCreateInfo = VkShaderModuleCreateInfo.calloc(memoryStack);
         vkShaderModuleCreateInfo.sType(16);
         vkShaderModuleCreateInfo.pCode(byteBuffer);
         LongBuffer longBuffer = memoryStack.mallocLong(1);
         int index = VK10.vkCreateShaderModule(this.device, vkShaderModuleCreateInfo, null, longBuffer);
         if (index != 0) {
            throw new IllegalStateException("Failed to create shader module: " + index);
         } else {
            return longBuffer.get(0);
         }
      }
   }

   public void createFramebuffers(VulkanSwapchain vulkanSwapchain) {
      this.destroyFramebuffers();

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         for (int i = 0; i < vulkanSwapchain.imageCount(); i++) {
            LongBuffer longBuffer = memoryStack.longs(vulkanSwapchain.imageView(i));
            VkFramebufferCreateInfo vkFramebufferCreateInfo = VkFramebufferCreateInfo.calloc(memoryStack);
            vkFramebufferCreateInfo.sType(37);
            vkFramebufferCreateInfo.renderPass(this.renderPass);
            vkFramebufferCreateInfo.pAttachments(longBuffer);
            vkFramebufferCreateInfo.width(vulkanSwapchain.width());
            vkFramebufferCreateInfo.height(vulkanSwapchain.height());
            vkFramebufferCreateInfo.layers(1);
            LongBuffer longBuffer2 = memoryStack.mallocLong(1);
            int index = VK10.vkCreateFramebuffer(this.device, vkFramebufferCreateInfo, null, longBuffer2);
            if (index != 0) {
               throw new IllegalStateException("Failed to create framebuffer: " + index);
            }

            this.framebuffers.add(longBuffer2.get(0));
         }
      }
   }

   private void destroyFramebuffers() {
      for (long time : this.framebuffers) {
         if (time != 0L) {
            VK10.vkDestroyFramebuffer(this.device, time, null);
         }
      }

      this.framebuffers.clear();
   }

   public void destroy() {
      this.destroyFramebuffers();
      if (this.graphicsPipeline != 0L) {
         VK10.vkDestroyPipeline(this.device, this.graphicsPipeline, null);
         this.graphicsPipeline = 0L;
      }

      if (this.pipelineLayout != 0L) {
         VK10.vkDestroyPipelineLayout(this.device, this.pipelineLayout, null);
         this.pipelineLayout = 0L;
      }

      if (this.renderPass != 0L) {
         VK10.vkDestroyRenderPass(this.device, this.renderPass, null);
         this.renderPass = 0L;
      }
   }
}
