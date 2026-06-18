package net.actionbar.mixin;

import net.minecraft.client.KeyMapping;
import net.actionbar.features.ActionSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ARCHITEKTUR: VIRTUAL STATE ROUTER
 * Fängt die Abfragen fremder Mods nach ihrem Tastenstatus ab.
 * Wenn die Mod-Fähigkeit unserem UI zugewiesen wurde, wird die physische Originaltaste
 * ignoriert und durch die Eingaben unserer Slot-Taste ersetzt.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {

    // Shadowing erlaubt uns, Vanilla-Felder zu verändern, ohne Reflection zu nutzen!
    @Shadow private int clickCount;

    @Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
    private void actionbar$onConsumeClick(CallbackInfoReturnable<Boolean> cir) {
        KeyMapping me = (KeyMapping) (Object) this;
        
        // Kollidiert diese Taste mit einer unserer Actionbar-Tasten (R, G, V)?
        if (ActionSystem.isColliding(me)) {
            // 1. Physische Klicks der Originaltaste löschen (verhindert Geisterklicks beim Entkoppeln)
            this.clickCount = 0; 
            
            // 2. Ist dieser Keybind aktuell einem unserer 3 Slots zugewiesen?
            if (ActionSystem.isHijacked(me)) {
                // Virtuellen Klick unserer eigenen Action-Taste zurückgeben
                cir.setReturnValue(ActionSystem.consumeSimulatedClick(me));
            } else {
                // Wenn er nicht zugewiesen ist, blockieren wir den Klick komplett!
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void actionbar$onIsDown(CallbackInfoReturnable<Boolean> cir) {
        KeyMapping me = (KeyMapping) (Object) this;
        
        // Kollidiert diese Taste mit einer unserer Actionbar-Tasten (R, G, V)?
        if (ActionSystem.isColliding(me)) {
            // Ist dieser Keybind aktuell einem unserer 3 Slots zugewiesen?
            if (ActionSystem.isHijacked(me)) {
                // Gibt den gedrückten Zustand unserer eigenen Action-Taste zurück
                cir.setReturnValue(ActionSystem.isSimulatedDown(me));
            } else {
                // Wenn er nicht zugewiesen ist, drücken wir ihn für die Original-Mod nicht!
                cir.setReturnValue(false);
            }
        }
    }
}