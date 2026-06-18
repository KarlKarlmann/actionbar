package net.actionbar.features;

import net.actionbar.ActionbarMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * ARCHITEKTUR: DECOUPLED ASSET ENGINE
 * Verwaltet das Exportieren von editierbaren Resourcepack-Vorlagen im .minecraft/resourcepacks-Verzeichnis.
 * Registriert sich selbstständig im Minecraft-Pausenmenü und lädt seine eigene Client-Konfiguration.
 */
@Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
public class ResourcePackExporter {

    private static boolean showExportButton = true;
    private static boolean configLoaded = false;
    private static final java.io.File CONFIG_FILE = new java.io.File(Minecraft.getInstance().gameDirectory, "config/actionbar.properties");

    // =========================================================================
    // EIGENE CONFIG-ENGINE FÜR REIN EXPORT-RELEVANTE SETTINGS
    // =========================================================================

    public static void loadConfig() {
        if (CONFIG_FILE.exists()) {
            try (InputStream input = Files.newInputStream(CONFIG_FILE.toPath())) {
                Properties prop = new Properties();
                prop.load(input);
                showExportButton = Boolean.parseBoolean(prop.getProperty("show_export_button", "true"));
            } catch (Exception e) {
                System.err.println("[ResourcePackExporter] Fehler beim Laden der Config: " + e.getMessage());
            }
        } else {
            saveConfig();
        }
    }

    public static void saveConfig() {
        try {
            java.io.File parent = CONFIG_FILE.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Properties prop = new Properties();
            prop.setProperty("show_export_button", String.valueOf(showExportButton));
            try (OutputStream output = Files.newOutputStream(CONFIG_FILE.toPath())) {
                prop.store(output, "Actionbar Configuration Settings\nSet show_export_button to false to hide the 'Export Resourcepack' button in the pause menu.");
            }
        } catch (Exception e) {
            System.err.println("[ResourcePackExporter] Fehler beim Speichern der Config: " + e.getMessage());
        }
    }

    private static void ensureConfigLoaded() {
        if (!configLoaded) {
            loadConfig();
            configLoaded = true;
        }
    }

    // =========================================================================
    // SCREEN INITIALISIERUNG (AUTOMATISCHER PAUSE-MENÜ HOOK)
    // =========================================================================

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        ensureConfigLoaded();
        if (!showExportButton) return;

        // Hookt sich völlig eigenständig in den PauseScreen ein, schützt das ActionSystem vor Code-Clog!
        if (event.getScreen() instanceof PauseScreen pauseScreen) {
            int width = pauseScreen.width;
            int height = pauseScreen.height;
            
            int btnWidth = 140;
            int btnHeight = 20;
            // Unten rechts in der Ecke platzieren - stört keine anderen Mod-UIs
            int x = width - btnWidth - 8;
            int y = height - btnHeight - 8;
            
            Button exportButton = Button.builder(
                Component.translatable("gui.actionbar.export_button"),
                b -> exportResourcePack()
            )
            .bounds(x, y, btnWidth, btnHeight)
            .tooltip(Tooltip.create(Component.translatable("gui.actionbar.export_button.tooltip")))
            .build();
            
            event.addListener(exportButton);
        }
    }

    // =========================================================================
    // INTELLIGENTE SAMMLUNG ALLER REGISTRIERTEN AKTIONEN
    // =========================================================================

    public static List<ResourceLocation> collectAllExportableActions() {
        List<ResourceLocation> all = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();

        // 1. Alle aktiven API-gesteuerten Fähigkeiten hinzufügen
        all.addAll(ActionSystem.getAllFoundActions());

        // 2. Sämtliche in Minecraft registrierten Key-Mappings durchforsten
        for (KeyMapping mapping : mc.options.keyMappings) {
            String cat = mapping.getCategory();

            // Nur noch explizit die eigene Kategorie der Actionbar überspringen,
            // da diese Tasten ja das HUD-Werkzeug und nicht das Ziel sind
            if (cat.equals("key.categories.actionbar")) {
                continue;
            }

            String modId = ActionSystem.KEYBIND_MOD_OWNERS.get(mapping);
            if (modId == null) {
                String lower = cat.toLowerCase(java.util.Locale.ROOT);
                lower = lower.replace("key.categories.", "").replace("key.category.", "");
                if (lower.startsWith("key.")) lower = lower.substring(4);
                if (lower.contains(".")) {
                    modId = lower.split("\\.")[0];
                } else {
                    modId = lower;
                }
            }

            if (modId != null) {
                modId = modId.replaceAll("[^a-z0-9_.-]", "");
            }

            // Wenn keine Mod-ID ermittelt werden konnte, weisen wir es dem Vanilla-Namespace "minecraft" zu,
            // anstatt die Taste komplett zu ignorieren.
            if (modId == null || modId.isEmpty() || modId.equals("unknown")) {
                modId = "minecraft";
            }

            // Nur noch absolute Fehlerfälle (wie leere Mappings) überspringen
            if (modId.equals("forge")) {
                continue;
            }

            String safeName = mapping.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
            ResourceLocation id = new ResourceLocation(modId, "keybind/" + safeName);
            
            if (!all.contains(id)) {
                all.add(id);
            }
        }

        return all;
    }

    // =========================================================================
    // EXPORT-PROZEDUR
    // =========================================================================

    public static void exportResourcePack() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        try {
            java.io.File mcDir = mc.gameDirectory;
            java.io.File packDir = new java.io.File(mcDir, "resourcepacks/Actionbar_Template_Pack");
            java.io.File metaFile = new java.io.File(packDir, "pack.mcmeta");
            java.io.File packPngFile = new java.io.File(packDir, "pack.png");
            java.io.File readmeFile = new java.io.File(packDir, "readme.txt");
            java.io.File keybindsDir = new java.io.File(packDir, "assets/actionbar/textures/gui/keybinds");

            // Skeleton-Ordnerstruktur anlegen
            if (!keybindsDir.exists()) {
                keybindsDir.mkdirs();
            }

            // pack.mcmeta schreiben
            if (!metaFile.exists()) {
                String mcmetaContent = "{\n" +
                        "  \"pack\": {\n" +
                        "    \"pack_format\": 15,\n" +
                        "    \"description\": \"Actionbar Vorlagen-Pack. Bearbeite diese PNGs!\"\n" +
                        "  }\n" +
                        "}\n";
                Files.writeString(metaFile.toPath(), mcmetaContent, java.nio.charset.StandardCharsets.UTF_8);
            }

            // pack.png (Vorschaubild) schreiben
            if (!packPngFile.exists()) {
                try (InputStream is = ResourcePackExporter.class.getResourceAsStream("/assets/actionbar/textures/gui/resourcepack.png")) {
                    if (is != null) {
                        Files.copy(is, packPngFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (Exception e) {
                    System.err.println("[ResourcePackExporter] Fehler beim Schreiben von pack.png: " + e.getMessage());
                }
            }

            // readme.txt (Instruktionen) schreiben
            if (!readmeFile.exists()) {
                String readmeContent = """
                        === ACTIONBAR CUSTOM RESOURCE PACK TEMPLATE ===

                        Thank you for exporting your custom Actionbar skill templates!
                        This template contains all the modded keybinds discovered on your client.
                        Follow these steps to customize, compile, and upload your work!

                        --- 1. HOW TO EDIT THE ICONS ---
                        - Open the "assets/actionbar/textures/gui/keybinds" directory.
                        - You will see files named like "[mod_id].[keybind_name].png".
                        - Open any of these files in an image editor (like Paint, Paint.NET, Aseprite, or Photoshop).
                        - Keep the canvas size at 16x16 pixels.
                        - Paint your custom icon, save it as PNG (make sure the filename stays exactly the same!).

                        --- 2. HOW TO TURN THIS INTO A RESOURCE PACK (.ZIP) ---
                        To share your pack with your friends or even the world, you need to compress it:
                        - Go inside this "Actionbar_Template_Pack" folder.
                        - Select ALL items inside (including "pack.mcmeta", "pack.png", "readme.txt", and the "assets" folder).
                        - IMPORTANT: Do NOT zip the outer "Actionbar_Template_Pack" folder itself! Zip only the files INSIDE it!
                        - Right-click the selected items and choose "Send to compressed (zipped) folder" or "Add to Archive...".
                        - Name your ZIP file something cool (e.g., "My_Cool_Actionbar_Icons.zip").

                        --- 3. TEST LIVE IN-GAME (RECOMMENDED BEFORE PUBLISHING) ---
                        - Move your ZIP (or just keep this open folder) into your ".minecraft/resourcepacks" folder.
                        - Activate it under Options > Resource Packs.
                        - Press "F3 + T" in-game to reload your assets instantly whenever you make changes!
                        - Verify that all your icons display correctly before uploading to CurseForge!

                        --- 4. HOW TO UPLOAD TO CURSEFORGE ---
                        - Log in to CurseForge and go to "Create a Project".
                        - Choose Class: "Resource Packs".
                        - Fill in your Title, Summary, and Description.
                        - Upload your created .zip file under the "Files" tab.
                        - Under "Relations" or "Dependencies":
                          * Add "Actionbar" (Project ID: 1579195) as a "Required Dependency" (this links your pack to our mod and makes it work!).
                        - Submit for approval!
                        - For a detailed guide on creating and submitting projects, check the official CurseForge guide:
                          https://support.curseforge.com/support/solutions/articles/9000197241-creating-and-submitting-a-project

                        Made with love. Happy customizing!
                        """;
                Files.writeString(readmeFile.toPath(), readmeContent, java.nio.charset.StandardCharsets.UTF_8);
            }

            int exportedCount = 0;
            int skippedCount = 0;

            // Alle gesammelten Aktionen (inklusive Vanilla!) durchgehen und kopieren
            for (ResourceLocation action : collectAllExportableActions()) {
                String idStr = action.toString();
                String modId = action.getNamespace();
                String safeName = action.getPath().replace("keybind/", "");
                String targetFileName = modId + "." + safeName + ".png";

                java.io.File targetFile = new java.io.File(keybindsDir, targetFileName);
                if (targetFile.exists()) {
                    skippedCount++;
                    continue; // Verhindert das Überschreiben bereits bearbeiteter Dateien des Spielers!
                }

                // Holt sich das korrekte Icon über die zentrale, gemeinsame Daten-Pipeline des ActionSystems
                Optional<InputStream> streamOpt = ActionSystem.getIconSourceStream(idStr);
                if (streamOpt.isPresent()) {
                    try (InputStream is = streamOpt.get()) {
                        Files.copy(is, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        exportedCount++;
                    } catch (Exception e) {
                        System.err.println("[ResourcePackExporter] Fehler beim Schreiben der Vorlage " + targetFileName + ": " + e.getMessage());
                    }
                }
            }

            // Rückmeldungen im Minecraft Ingame-Chat ausgeben
            mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.success").withStyle(ChatFormatting.GREEN));
            mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.folder", "resourcepacks/Actionbar_Template_Pack").withStyle(ChatFormatting.GRAY));
            if (exportedCount > 0) {
                mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.exported", exportedCount).withStyle(ChatFormatting.YELLOW));
            }
            if (skippedCount > 0) {
                mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.skipped", skippedCount).withStyle(ChatFormatting.GOLD));
            }
            mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.reload_hint").withStyle(ChatFormatting.AQUA));

        } catch (Exception e) {
            mc.player.sendSystemMessage(Component.translatable("chat.actionbar.export.error", e.getMessage()).withStyle(ChatFormatting.RED));
            e.printStackTrace();
        }
    }
}