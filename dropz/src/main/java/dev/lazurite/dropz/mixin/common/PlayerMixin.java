package dev.lazurite.dropz.mixin.common;

import dev.lazurite.dropz.util.Config;
import dev.lazurite.rayon.api.EntityPhysicsElement;
import dev.lazurite.toolbox.api.math.QuaternionHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Throws dropped items with a rigid body impulse, harder while sneaking.
 */
@Mixin(Player.class)
public class PlayerMixin {

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
    public void drop$RETURN(ItemStack stack, boolean throwRandomly, boolean retainOwnership, CallbackInfoReturnable<ItemEntity> info) {
        if (!Config.dropzEnabled) return;

        final var itemEntity = info.getReturnValue();
        final var player = (Player) (Object) this;

        if (itemEntity == null || !player.isAlive()) return;

        final var element = (EntityPhysicsElement) itemEntity;
        final var random = player.getRandom();
        final var look = player.getViewVector(1.0f).normalize();
        final var position = itemEntity.position().add(look.scale(0.05)).add(0, itemEntity.getEyeHeight(), 0);

        itemEntity.absMoveTo(position.x(), position.y(), position.z());

        final var rotation = new Quaternionf(0, 0, 0, 1);
        QuaternionHelper.rotateX(rotation, random.nextInt(180));
        QuaternionHelper.rotateY(rotation, random.nextInt(180));
        QuaternionHelper.rotateZ(rotation, random.nextInt(180));
        element.setPhysicsRotation(rotation);
        element.setAngularVelocity(random.nextInt(8) - 4, random.nextInt(8) - 4, random.nextInt(8) - 4);

        final double speed = player.isShiftKeyDown() ? 16.0 * Config.yeetMultiplier : 2.0;
        element.setLinearVelocity(look.x * speed, look.y * speed, look.z * speed);
    }
}
