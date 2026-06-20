package net.actionbar.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.actionbar.client.gui.ActionbarInventoryScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// priority = 100 gehört HIER in die @Mixin Annotation (Standard ist 1000)
// Ein niedrigerer Wert bedeutet, dass unser Mixin VOR EMI (das 1000 nutzt) aufgerufen wird!
@Mixin(value = MouseHandler.class, priority = 100)
public class MouseHandlerMixin {

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void actionbar$interceptEarlyClick(long window, int button, int action, int mods, CallbackInfo ci) {
        // Wir interessieren uns nur für das "Drücken" der Taste, nicht das Loslassen (GLFW_RELEASE)
        if (action == GLFW.GLFW_PRESS) {
            Minecraft mc = Minecraft.getInstance();
            
            if (mc.screen instanceof InventoryScreen inv) {
                // Wir müssen die rohen Hardware-Pixel-Koordinaten der Maus in die Skalierten GUI-Koordinaten umrechnen
                double mouseX = mc.mouseHandler.xpos() * (double) mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth();
                double mouseY = mc.mouseHandler.ypos() * (double) mc.getWindow().getGuiScaledHeight() / (double) mc.getWindow().getScreenHeight();

                // Wenn unsere Actionbar den Klick abfängt und verarbeitet, töten wir das gesamte Hardware-Event!
                // Dadurch wird der Klick nie an EMI, JEI oder das Vanilla InventoryScreen weitergegeben.
                if (ActionbarInventoryScreen.handleEarlyClick(inv, mouseX, mouseY, button)) {
                    ci.cancel();
                }
            }
        }
    }
}