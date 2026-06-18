package net.actionbar;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.MinecraftForge;

/**
 * Die Hauptklasse der Actionbar-Mod.
 * Da dies ein reines Frontend/Client-System ist, benötigen wir hier 
 * keine Blöcke, Items oder komplexen Server-Netzwerkkanäle.
 */
@Mod(ActionbarMod.MODID)
public class ActionbarMod {
    public static final Logger LOGGER = LogManager.getLogger(ActionbarMod.class);
    public static final String MODID = "actionbar";

    public ActionbarMod() {
        // Den Forge Mod-Event-Bus holen
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();

        // Standard Forge Event-Bus registrieren
        MinecraftForge.EVENT_BUS.register(this);
        
        LOGGER.info("Actionbar Mod erfolgreich geladen! (Standalone Frontend)");
    }
}