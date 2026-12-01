package dev.lazurite.dropz.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lazurite.dropz.util.Config;
import dev.lazurite.dropz.util.ItemStorage;
import dev.lazurite.rayon.api.EntityPhysicsElement;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the vanilla renderer: the item is drawn with the rigid body's rotation instead of
 * hovering and spinning on its own.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin extends EntityRenderer<ItemEntity> {

    @Shadow @Final private ItemRenderer itemRenderer;

    @Unique private final Quaternionf dropz$rotation = new Quaternionf();

    private ItemEntityRendererMixin(EntityRendererProvider.Context context) {
        super(context);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    public void render$HEAD(ItemEntity itemEntity, float yaw, float tickDelta, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (!Config.dropzEnabled) return;

        final var itemStack = itemEntity.getItem();
        final var element = (EntityPhysicsElement) itemEntity;
        final var box = ((ItemStorage) element).getBox();
        final var bakedModel = this.itemRenderer.getModel(itemStack, itemEntity.level(), null, light);
        final var translation = bakedModel.getTransforms().getTransform(ItemDisplayContext.GROUND).translation;

        poseStack.pushPose();
        poseStack.mulPose(element.getPhysicsRotation(this.dropz$rotation, tickDelta));
        poseStack.translate(-translation.x(), -translation.y(), -translation.z());

        if (itemStack.getItem() instanceof BlockItem && box != null) {
            poseStack.translate(0.0, 0.125f - box.getYsize() * 0.5f, 0.0);
        }

        this.itemRenderer.render(itemStack, ItemDisplayContext.GROUND, false, poseStack, buffer, light, OverlayTexture.NO_OVERLAY, bakedModel);
        poseStack.popPose();
        ci.cancel();
    }
}
