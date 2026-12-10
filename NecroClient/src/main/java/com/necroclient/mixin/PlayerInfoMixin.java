package com.necroclient.mixin;

import com.mojang.authlib.GameProfile;
import com.necroclient.cosmetics.ClientCosmeticsManager;
import com.necroclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {
    @Shadow
    public abstract GameProfile getProfile();

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void necro$injectClientCosmetics(CallbackInfoReturnable<PlayerSkin> cir) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.clientCosmetics.isEnabled()) {
            return;
        }
        PlayerSkin skin = cir.getReturnValue();
        if (skin == null) {
            return;
        }
        if (skin.cape() != null && !mm.overrideVanillaCape.getValue()) {
            return;
        }
        GameProfile profile = this.getProfile();
        if (profile == null || profile.id() == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!mm.cosmeticsSelf.getValue() && mc.player != null && profile.id().equals(mc.player.getUUID())) {
            return;
        }

        ClientAsset.Texture clientCape = ClientCosmeticsManager.getCapeTexture(
            profile.id(),
            profile.name(),
            mm.cosmeticsProvider.getValue()
        );
        if (clientCape != null) {
            ClientAsset.Texture elytra = skin.elytra() != null ? skin.elytra() : clientCape;
            cir.setReturnValue(new PlayerSkin(skin.body(), clientCape, elytra, skin.model(), skin.secure()));
        }
    }
}
