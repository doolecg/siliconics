package dev.siliconics.mc;

import net.minecraft.client.renderer.block.model.ItemCameraTransforms;

public enum ItemDisplayContext {
    GUI(ItemCameraTransforms.TransformType.GUI), FIXED(ItemCameraTransforms.TransformType.FIXED);
    final ItemCameraTransforms.TransformType type;
    ItemDisplayContext(ItemCameraTransforms.TransformType type) { this.type = type; }
}
