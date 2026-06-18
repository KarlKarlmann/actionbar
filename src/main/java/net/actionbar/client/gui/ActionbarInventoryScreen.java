package net.actionbar.client.gui;

import com.mojang.datafixers.util.Either;
import net.actionbar.ActionbarMod;
import net.actionbar.features.ActionSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles inventory UI rendering and interaction.
 * Berechnet das stufenlose Fächer-Layout und die Karteikarten-Reiter (Bypass).
 */
@Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
public class ActionbarInventoryScreen {

    private static int activeMenuSlot = -1;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen) {
            ActionSystem.refreshCalculatedActions();
        }
    }

    @SubscribeEvent
    public static void onInventoryRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) return;
        GuiGraphics gui = event.getGuiGraphics();
        int xBase = inv.width / 2 + 95; 
        int yBase = inv.height - 22;

        String tooltipToRender = null; 

        gui.pose().pushPose();
        gui.pose().translate(0.0f, 0.0f, 800.0f);

        for (int i = 1; i <= 3; i++) {
            int x = xBase + (i - 1) * 22;
            boolean hovered = event.getMouseX() >= x && event.getMouseX() <= x + 20 && event.getMouseY() >= yBase && event.getMouseY() <= yBase + 20;
            
            // Nutzt nun die zentrale statische Methode aus dem ActionSystem!
            List<String> bypassedForSlot = ActionSystem.getBypassedSkillsForSlot(i);
            int hoveredTabIdx = -1;

            for (int j = bypassedForSlot.size() - 1; j >= 0; j--) {
                int tabY = yBase - 6 - j * 5;
                boolean tabHovered = event.getMouseX() >= x + 1 && event.getMouseX() <= x + 19 
                        && event.getMouseY() >= tabY && event.getMouseY() <= tabY + 5;
                
                if (tabHovered && hoveredTabIdx == -1 && !hovered && activeMenuSlot == -1) {
                    hoveredTabIdx = j;
                    tooltipToRender = bypassedForSlot.get(j);
                }

                renderBypassedTab(gui, bypassedForSlot.get(j), x + 1, tabY, hoveredTabIdx == j);
            }

            gui.fill(x, yBase, x + 20, yBase + 20, hovered ? 0xCC444444 : 0xAA222222);
            gui.renderOutline(x, yBase, 20, 20, activeMenuSlot == i ? 0xFF00FFFF : 0xFFFFFFFF);

            String currentActionId = ActionSystem.getClientSlot(i);
            if (!currentActionId.isEmpty()) {
                ResourceLocation icon = ActionSystem.getActionIcon(currentActionId);
                if (icon != null) {
                    gui.blit(icon, x + 2, yBase + 2, 0, 0, 16, 16, 16, 16);
                }
                if (hovered) tooltipToRender = currentActionId;
            }

            if (activeMenuSlot == i) {
                String hoveredSkill = renderSkillList(gui, event.getMouseX(), event.getMouseY(), x, yBase);
                if (hoveredSkill != null) tooltipToRender = hoveredSkill;
            }
        }

        if (tooltipToRender != null) {
            ItemStack dummyStack = new ItemStack(Items.PAPER);
            dummyStack.getOrCreateTag().putString("actionbar_tooltip", tooltipToRender);
            gui.renderTooltip(Minecraft.getInstance().font, dummyStack, event.getMouseX(), event.getMouseY());
        }

        gui.pose().popPose();
    }

    @SubscribeEvent
    public static void onGatherTooltip(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        if (stack.hasTag() && stack.getTag().contains("actionbar_tooltip")) {
            String actionId = stack.getTag().getString("actionbar_tooltip");
            event.getTooltipElements().clear();
            List<Either<FormattedText, TooltipComponent>> data = ActionSystem.getActionTooltip(actionId);
            event.getTooltipElements().addAll(data);
        }
    }

    private static void renderBypassedTab(GuiGraphics gui, String skillId, int x, int y, boolean isHovered) {
        int renderY = isHovered ? y - 2 : y;
        gui.fill(x, renderY, x + 18, renderY + 18, isHovered ? 0xDDCC7700 : 0xDD884400);
        gui.renderOutline(x, renderY, 18, 18, isHovered ? 0xFFFFBB00 : 0x88FF8800);
        
        ResourceLocation icon = ActionSystem.getActionIcon(skillId);
        if (icon != null) {
            gui.blit(icon, x + 1, renderY + 1, 0, 0, 16, 16, 16, 16);
        }
    }

    private static void renderElement(GuiGraphics gui, ResourceLocation skillId, int idx, int step, int x, int y, boolean isHovered) {
        int sy = y - 22 - (idx * step);
        boolean isBypassed = ActionSystem.isBypassed(skillId.toString());
        boolean isHidden = ActionSystem.isHidden(skillId.toString());
        int renderX = isHovered ? (activeMenuSlot == 3 ? x - 2 : x + 2) : x;
        
        int backgroundColor;
        if (isHidden) backgroundColor = isHovered ? 0xDD772222 : 0xDD441111;
        else if (isBypassed) backgroundColor = isHovered ? 0xDDCC7700 : 0xDD884400;
        else backgroundColor = isHovered ? 0xDD666666 : 0xDD333333;

        gui.fill(renderX, sy, renderX + 18, sy + 18, backgroundColor);

        int outlineColor;
        if (isHidden) outlineColor = isHovered ? 0xFFFF3333 : 0x88FF3333;
        else if (isBypassed) outlineColor = isHovered ? 0xFFFFBB00 : 0x88FF8800;
        else outlineColor = isHovered ? 0xFF00FFFF : 0x55FFFFFF;
        
        gui.renderOutline(renderX, sy, 18, 18, outlineColor);
        
        ResourceLocation icon = ActionSystem.getActionIcon(skillId.toString());
        if (icon != null) gui.blit(icon, renderX + 1, sy + 1, 0, 0, 16, 16, 16, 16);

        if (isBypassed && ActionSystem.EXTERNAL_KEYBIND_MAP.containsKey(skillId.toString())) {
            net.minecraft.client.KeyMapping mapping = ActionSystem.EXTERNAL_KEYBIND_MAP.get(skillId.toString());
            String keyText = mapping.getTranslatedKeyMessage().getString();
            if (keyText.length() > 2) keyText = keyText.substring(0, 2);

            gui.pose().pushPose();
            gui.pose().translate(0, 0, 400);
            gui.pose().scale(0.5f, 0.5f, 0.5f);
            gui.drawString(Minecraft.getInstance().font, keyText, (renderX + 11) * 2, (sy + 11) * 2, 0xFFFF55, true);
            gui.pose().popPose();
        }
    }

    private static String renderSkillList(GuiGraphics gui, int mx, int my, int x, int y) {
        boolean showAll = net.minecraft.client.gui.screens.Screen.hasShiftDown();
        
        List<ResourceLocation> listToRender = new ArrayList<>();
        List<ResourceLocation> sourceList = showAll ? ActionSystem.getAllFoundActions() : ActionSystem.getAvailableActions();
        
        for (ResourceLocation loc : sourceList) {
            if (!ActionSystem.isBypassed(loc.toString())) {
                listToRender.add(loc);
            }
        }
        
        if (listToRender.isEmpty()) return null;

        int step = 20;
        if (listToRender.size() > 6) step = Math.max(4, 20 - (listToRender.size() - 6));
        int hoveredIdx = -1;

        for (int i = 0; i < listToRender.size(); i++) {
            int sy = y - 22 - (i * step);
            if (mx >= x && mx <= x + 18 && my >= sy && my <= sy + 18) {
                hoveredIdx = i;
                break; 
            }
        }

        for (int i = listToRender.size() - 1; i >= 0; i--) {
            if (i == hoveredIdx) continue;
            renderElement(gui, listToRender.get(i), i, step, x, y, false);
        }

        if (hoveredIdx != -1) {
            renderElement(gui, listToRender.get(hoveredIdx), hoveredIdx, step, x, y, true);
            return listToRender.get(hoveredIdx).toString();
        }
        return null;
    }

    @SubscribeEvent
    public static void onInventoryClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) return;
        int xBase = inv.width / 2 + 95; 
        int yBase = inv.height - 22;

        int clickedButton = event.getButton();

        if (activeMenuSlot == -1) {
            for (int i = 1; i <= 3; i++) {
                int x = xBase + (i - 1) * 22;
                List<String> bypassedForSlot = ActionSystem.getBypassedSkillsForSlot(i);
                for (int j = 0; j < bypassedForSlot.size(); j++) {
                    int tabY = yBase - 6 - j * 5;
                    boolean tabHovered = event.getMouseX() >= x + 1 && event.getMouseX() <= x + 19 
                            && event.getMouseY() >= tabY && event.getMouseY() <= tabY + 5;
                    
                    if (tabHovered) {
                        String idStr = bypassedForSlot.get(j);
                        if (net.minecraft.client.gui.screens.Screen.hasControlDown() && (clickedButton == 0 || clickedButton == 1)) {
                            ActionSystem.toggleBypass(idStr);
                            event.setCanceled(true);
                            return;
                        } 
                        else if (clickedButton == 1) {
                            ActionSystem.toggleHide(idStr);
                            event.setCanceled(true);
                            return;
                        }
                    }
                }
            }
        }

        if (activeMenuSlot != -1) {
            int x = xBase + (activeMenuSlot - 1) * 22;
            boolean showAll = net.minecraft.client.gui.screens.Screen.hasShiftDown();
            
            List<ResourceLocation> listToRender = new ArrayList<>();
            List<ResourceLocation> sourceList = showAll ? ActionSystem.getAllFoundActions() : ActionSystem.getAvailableActions();
            
            for (ResourceLocation loc : sourceList) {
                if (!ActionSystem.isBypassed(loc.toString())) {
                    listToRender.add(loc);
                }
            }

            int step = 20;
            if (listToRender.size() > 6) step = Math.max(4, 20 - (listToRender.size() - 6));
            int clickedIdx = -1;

            for (int idx = 0; idx < listToRender.size(); idx++) {
                int sy = yBase - (idx * step) - 22;
                if (event.getMouseX() >= x && event.getMouseX() <= x + 18 && event.getMouseY() >= sy && event.getMouseY() <= sy + 18) {
                    clickedIdx = idx;
                    break;
                }
            }

            if (clickedIdx != -1) {
                String idStr = listToRender.get(clickedIdx).toString();
                
                if (net.minecraft.client.gui.screens.Screen.hasControlDown() && (clickedButton == 0 || clickedButton == 1)) {
                    ActionSystem.toggleBypass(idStr);
                    event.setCanceled(true);
                    return;
                }
                
                if (clickedButton == 1) { 
                    ActionSystem.toggleHide(idStr);
                    event.setCanceled(true);
                    return;
                } 
                else if (clickedButton == 0) { 
                    if (!ActionSystem.isHidden(idStr) && !ActionSystem.isBypassed(idStr)) {
                        ActionSystem.setSlotRuneId(activeMenuSlot, idStr);
                        activeMenuSlot = -1;
                    }
                    event.setCanceled(true);
                    return;
                }
            }
        }

        for (int i = 1; i <= 3; i++) {
            int x = xBase + (i - 1) * 22;
            if (event.getMouseX() >= x && event.getMouseX() <= x + 20 && event.getMouseY() >= yBase && event.getMouseY() <= yBase + 20) {
                if (clickedButton == 0) activeMenuSlot = (activeMenuSlot == i) ? -1 : i;
                event.setCanceled(true);
                return;
            }
        }
        activeMenuSlot = -1;
    }
}