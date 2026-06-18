package net.actionbar.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.actionbar.features.ActionSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RegisterKeyMappingsEvent.class, remap = false)
public class RegisterKeyMappingsEventMixin {
    
    @Inject(method = "register(Lnet/minecraft/client/KeyMapping;)V", at = @At("HEAD"), remap = false)
    private void actionbar$onKeybindRegister(KeyMapping key, CallbackInfo ci) {
        // Forge weiß in dieser Millisekunde EXAKT, welche Mod den Code gerade ausführt!
        String modId = ModLoadingContext.get().getActiveNamespace();
        
        // Wir tackern die Taste und die echte Mod-ID zusammen
        if (modId != null && !modId.equals("minecraft") && !modId.equals("forge")) {
            ActionSystem.registerKeybindOrigin(key, modId);
        }
    }
}