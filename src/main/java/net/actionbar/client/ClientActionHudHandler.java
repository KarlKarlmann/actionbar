package net.actionbar.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.actionbar.ActionbarMod;
import net.actionbar.features.ActionSystem;

import java.util.List;

/**
 * Handles in-game HUD rendering for action slots.
 * Zeichnet die Actionbar-Slots und Karteikarten-Reiter im Spiel.
 */
@Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
public class ClientActionHudHandler {

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return;
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;

        renderActionSlots(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    private static void renderActionSlots(GuiGraphics graphics, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        
        int startX = width / 2 + 95; 
        int y = height - 22; 

        for (int i = 1; i <= 3; i++) {
            int slotX = startX + (i - 1) * 22;

            // Holt die Bypass-Skills zentral aus dem ActionSystem
            List<String> bypassedForSlot = ActionSystem.getBypassedSkillsForSlot(i);
            for (int j = bypassedForSlot.size() - 1; j >= 0; j--) {
                String bypassedId = bypassedForSlot.get(j);
                ResourceLocation tabIcon = ActionSystem.getActionIcon(bypassedId);
                if (tabIcon != null) {
                    int tabY = y - 4 - j * 4; 
                    
                    graphics.fill(slotX + 1, tabY, slotX + 19, tabY + 18, 0xAA884400);
                    graphics.renderOutline(slotX + 1, tabY, 18, 18, 0x88FF8800);

                    int cd = ActionSystem.getActionCooldown(bypassedId);
                    if (cd > 0) {
                        RenderSystem.setShaderColor(0.3f, 0.3f, 0.3f, 1.0f);
                        graphics.blit(tabIcon, slotX + 2, tabY + 1, 0, 0, 16, 16, 16, 16);
                        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                    } else {
                        graphics.blit(tabIcon, slotX + 2, tabY + 1, 0, 0, 16, 16, 16, 16);
                    }
                }
            }

            String actionId = ActionSystem.getClientSlot(i);
            if (actionId.isEmpty()) {
                if (!bypassedForSlot.isEmpty()) {
                    graphics.fill(slotX, y, slotX + 20, y + 20, 0x33000000);
                    graphics.renderOutline(slotX, y, 20, 20, 0x55FFFFFF);
                    
                    String keyName = ActionSystem.getKeyName(i);
                    graphics.pose().pushPose();
                    graphics.pose().scale(0.5f, 0.5f, 0.5f);
                    graphics.drawString(mc.font, keyName, (slotX + 14) * 2, (y + 14) * 2, 0x999999, true);
                    graphics.pose().popPose();
                }
                continue;
            }

            ResourceLocation icon = ActionSystem.getActionIcon(actionId);
            if (icon == null) continue;

            graphics.fill(slotX, y, slotX + 20, y + 20, 0x66000000);
            graphics.renderOutline(slotX, y, 20, 20, 0xFF444444);

            int cooldownSeconds = ActionSystem.getActionCooldown(actionId);
            boolean isOnCooldown = cooldownSeconds > 0;

            if (isOnCooldown) {
                RenderSystem.setShaderColor(0.3f, 0.3f, 0.3f, 1.0f);
                graphics.blit(icon, slotX + 2, y + 2, 0, 0, 16, 16, 16, 16);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.drawCenteredString(mc.font, String.valueOf(cooldownSeconds), slotX + 10, y + 6, 0xFFFFFF);
                graphics.pose().popPose();
            } else {
                graphics.blit(icon, slotX + 2, y + 2, 0, 0, 16, 16, 16, 16);
            }

            String keyName = ActionSystem.getKeyName(i);
            graphics.pose().pushPose();
            graphics.pose().scale(0.5f, 0.5f, 0.5f);
            graphics.drawString(mc.font, keyName, (slotX + 14) * 2, (y + 14) * 2, 0xFFFF00, true);
            graphics.pose().popPose();
        }
    }
}