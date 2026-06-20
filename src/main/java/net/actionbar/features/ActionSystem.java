package net.actionbar.features;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import net.actionbar.ActionbarMod;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * Kernsystem zur Verwaltung von Action-Bars und Key-Hijacking.
 * Verwaltet den Status von Hotkeys, Cooldowns, Bypass- und Hide-Listen.
 */
@Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
public class ActionSystem {

    public static KeyMapping KEY_ACTION_1, KEY_ACTION_2, KEY_ACTION_3;
    
    // Index 0 wird bewusst ignoriert, um ein 1-basiertes Mapping (Slots 1-3) zu ermöglichen.
    private static final String[] CLIENT_SLOTS = new String[]{"", "", "", ""};
    private static final List<ResourceLocation> CALCULATED_ACTIONS_CACHE = new ArrayList<>();
    private static final Map<ResourceLocation, Integer> ACTION_LEVEL_CACHE = new HashMap<>();

    public static final Map<String, KeyMapping> EXTERNAL_KEYBIND_MAP = new HashMap<>();
    public static final Map<String, Long> COOLDOWN_EXPIRY_MAP = new HashMap<>();
    private static final Map<String, ResourceLocation> MOD_LOGO_CACHE = new HashMap<>();
    private static final Map<String, ResourceLocation> SPECIFIC_ICON_CACHE = new HashMap<>();
    private static final int[] SIMULATED_CLICKS = new int[4];
    public static final Map<KeyMapping, String> KEYBIND_MOD_OWNERS = new IdentityHashMap<>();

    private static boolean showExportButton = true;
    private static boolean configLoaded = false;
    
    // Lazy Initialization für File-Objekte verhindert Probleme beim Classloading
    private static java.io.File getConfigFile() { return new java.io.File(Minecraft.getInstance().gameDirectory, "config/actionbar.properties"); }
    private static java.io.File getBypassFile() { return new java.io.File(Minecraft.getInstance().gameDirectory, "config/actionbar_bypass.txt"); }
    private static java.io.File getHideFile() { return new java.io.File(Minecraft.getInstance().gameDirectory, "config/actionbar_hide.txt"); }

    private static final Set<String> BYPASSED_ACTIONS = new HashSet<>();
    private static final Set<String> HIDDEN_ACTIONS = new HashSet<>();
    private static final List<ResourceLocation> ALL_FOUND_ACTIONS = new ArrayList<>();
    
    private static boolean listsLoaded = false;

    // =========================================================================
    // CONFIG & PERSISTENZ
    // =========================================================================

    public static void loadConfig() {
        java.io.File file = getConfigFile();
        if (file.exists()) {
            try (InputStream input = Files.newInputStream(file.toPath())) {
                Properties prop = new Properties();
                prop.load(input);
                showExportButton = Boolean.parseBoolean(prop.getProperty("show_export_button", "true"));
            } catch (Exception e) {
                System.err.println("[ActionSystem] Fehler beim Laden der Config: " + e.getMessage());
            }
        } else {
            saveConfig();
        }
    }

    public static void saveConfig() {
        java.io.File file = getConfigFile();
        try {
            java.io.File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Properties prop = new Properties();
            prop.setProperty("show_export_button", String.valueOf(showExportButton));
            try (OutputStream output = Files.newOutputStream(file.toPath())) {
                prop.store(output, "Actionbar Configuration");
            }
        } catch (Exception e) {
            System.err.println("[ActionSystem] Fehler beim Speichern der Config: " + e.getMessage());
        }
    }

    private static void ensureConfigLoaded() {
        if (!configLoaded) {
            loadConfig();
            configLoaded = true;
        }
    }

    public static void loadBypassAndHideLists() {
        BYPASSED_ACTIONS.clear();
        HIDDEN_ACTIONS.clear();

        loadListFromFile(getBypassFile(), BYPASSED_ACTIONS);
        loadListFromFile(getHideFile(), HIDDEN_ACTIONS);
    }

    private static void loadListFromFile(java.io.File file, Set<String> targetSet) {
        if (!file.exists()) return;
        try {
            List<String> lines = Files.readAllLines(file.toPath(), java.nio.charset.StandardCharsets.UTF_8);
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) targetSet.add(trimmed);
            }
        } catch (Exception e) {
            System.err.println("[ActionSystem] Fehler beim Laden von " + file.getName() + ": " + e.getMessage());
        }
    }

    public static void saveBypassList() { saveListToFile(getBypassFile(), BYPASSED_ACTIONS); }
    public static void saveHideList() { saveListToFile(getHideFile(), HIDDEN_ACTIONS); }

    private static void saveListToFile(java.io.File file, Set<String> data) {
        try {
            java.io.File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Files.write(file.toPath(), data, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[ActionSystem] Fehler beim Speichern von " + file.getName() + ": " + e.getMessage());
        }
    }

    // =========================================================================
    // STATE MANAGEMENT (BYPASS / HIDE)
    // =========================================================================

    public static boolean isBypassed(String id) { return BYPASSED_ACTIONS.contains(id); }
    public static boolean isHidden(String id) { return HIDDEN_ACTIONS.contains(id); }

    public static void toggleBypass(String id) {
        if (BYPASSED_ACTIONS.contains(id)) BYPASSED_ACTIONS.remove(id);
        else {
            BYPASSED_ACTIONS.add(id);
            clearSlotIfMatches(id);
        }
        saveBypassList();
        refreshCalculatedActions();
    }

    public static void toggleHide(String id) {
        if (HIDDEN_ACTIONS.contains(id)) HIDDEN_ACTIONS.remove(id);
        else {
            HIDDEN_ACTIONS.add(id);
            BYPASSED_ACTIONS.remove(id); 
            clearSlotIfMatches(id);
        }
        saveHideList();
        refreshCalculatedActions();
    }

    private static void clearSlotIfMatches(String id) {
        for (int s = 1; s <= 3; s++) {
            if (CLIENT_SLOTS[s].equals(id)) CLIENT_SLOTS[s] = "";
        }
    }

    /**
     * Filtert alle im Bypass befindlichen Fähigkeiten heraus, die der physischen Taste 
     * eines bestimmten Actionbar-Slots nativ zugeordnet sind.
     */
    public static List<String> getBypassedSkillsForSlot(int slot) {
        List<String> list = new ArrayList<>();
        for (ResourceLocation loc : ALL_FOUND_ACTIONS) {
            String idStr = loc.toString();
            if (isBypassed(idStr)) {
                KeyMapping mapping = EXTERNAL_KEYBIND_MAP.get(idStr);
                if (mapping != null) {
                    com.mojang.blaze3d.platform.InputConstants.Key extKey = mapping.getKey();
                    KeyMapping actionKey = (slot == 1) ? KEY_ACTION_1 : (slot == 2) ? KEY_ACTION_2 : KEY_ACTION_3;
                    if (actionKey != null && extKey.equals(actionKey.getKey())) {
                        list.add(idStr);
                    }
                }
            }
        }
        return list;
    }

    public static void clearGraphicsCaches() {
        SPECIFIC_ICON_CACHE.clear();
        MOD_LOGO_CACHE.clear();
    }

    // =========================================================================
    // API & GATHERING
    // =========================================================================

    public interface ActionGatherer { void gather(List<ResourceLocation> activeActions, Map<ResourceLocation, Integer> actionLevels); }
    public interface ActionDataProvider {
        ResourceLocation getIcon(String id);
        List<Either<FormattedText, TooltipComponent>> getTooltip(String id, int level);
        int getCooldown(String id);
    }
    public interface ActionTriggerHandler { boolean onTrigger(String id, int slot); }

    private static final List<ActionGatherer> GATHERERS = new ArrayList<>();
    private static final List<ActionDataProvider> DATA_PROVIDERS = new ArrayList<>();
    private static final List<ActionTriggerHandler> TRIGGER_HANDLERS = new ArrayList<>();

    public static void registerGatherer(ActionGatherer gatherer) { GATHERERS.add(gatherer); }
    public static void registerDataProvider(ActionDataProvider provider) { DATA_PROVIDERS.add(provider); }
    public static void registerTriggerHandler(ActionTriggerHandler handler) { TRIGGER_HANDLERS.add(handler); }

    public static void registerKeybindOrigin(KeyMapping mapping, String modId) {
        KEYBIND_MOD_OWNERS.put(mapping, modId);
    }

    @Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            String cat = "key.categories.actionbar";
            KEY_ACTION_1 = new KeyMapping("key.actionbar.action_1", GLFW.GLFW_KEY_R, cat);
            KEY_ACTION_2 = new KeyMapping("key.actionbar.action_2", GLFW.GLFW_KEY_G, cat);
            KEY_ACTION_3 = new KeyMapping("key.actionbar.action_3", GLFW.GLFW_KEY_V, cat);
            event.register(KEY_ACTION_1); 
            event.register(KEY_ACTION_2); 
            event.register(KEY_ACTION_3);
        }

        @SubscribeEvent
        public static void registerReloadListener(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new net.minecraft.server.packs.resources.PreparableReloadListener() {
                @Override
                public java.util.concurrent.CompletableFuture<Void> reload(
                        PreparationBarrier barrier, net.minecraft.server.packs.resources.ResourceManager resourceManager,
                        net.minecraft.util.profiling.ProfilerFiller preparationsProfiler, net.minecraft.util.profiling.ProfilerFiller reloadProfiler,
                        java.util.concurrent.Executor backgroundExecutor, java.util.concurrent.Executor gameExecutor) {
                    return barrier.wait(net.minecraft.util.Unit.INSTANCE).thenAcceptAsync(v -> clearGraphicsCaches(), gameExecutor);
                }
            });
        }
    }

    // =========================================================================
    // CORE LOGIK
    // =========================================================================

    public static void refreshCalculatedActions() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        ensureSystemReady();
        clearActionStates();
        
        gatherApiActions();
        scanKeybindings(mc);
        applyHideFilter();
        fixGhostSlots();
        applyAutoFill();
    }

    private static void ensureSystemReady() {
        ensureConfigLoaded();
        if (!listsLoaded) {
            loadBypassAndHideLists();
            listsLoaded = true;
        }
    }

    private static void clearActionStates() {
        ALL_FOUND_ACTIONS.clear();
        ACTION_LEVEL_CACHE.clear(); 
        EXTERNAL_KEYBIND_MAP.clear();
        CALCULATED_ACTIONS_CACHE.clear();
    }

    private static void gatherApiActions() {
        List<ResourceLocation> collectedFromAPI = new ArrayList<>();
        for (ActionGatherer gatherer : GATHERERS) {
            gatherer.gather(collectedFromAPI, ACTION_LEVEL_CACHE);
        }
        ALL_FOUND_ACTIONS.addAll(collectedFromAPI);
    }

    private static void scanKeybindings(Minecraft mc) {
        com.mojang.blaze3d.platform.InputConstants.Key key1 = KEY_ACTION_1.getKey();
        com.mojang.blaze3d.platform.InputConstants.Key key2 = KEY_ACTION_2.getKey();
        com.mojang.blaze3d.platform.InputConstants.Key key3 = KEY_ACTION_3.getKey();

        for (KeyMapping mapping : mc.options.keyMappings) {
            String cat = mapping.getCategory();
            if (cat.equals("key.categories.actionbar") || mapping == KEY_ACTION_1 || mapping == KEY_ACTION_2 || mapping == KEY_ACTION_3) continue;

            com.mojang.blaze3d.platform.InputConstants.Key extKey = mapping.getKey();
            if (extKey.getValue() == com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue()) continue;

            if (extKey.equals(key1) || extKey.equals(key2) || extKey.equals(key3)) {
                String safeName = mapping.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
                String modId = KEYBIND_MOD_OWNERS.get(mapping);
                if (modId == null) {
                    modId = fallbackExtractModId(cat).replaceAll("[^a-z0-9_.-]", "");
                    if (modId.isEmpty()) modId = "unknown";
                }
                ResourceLocation id = new ResourceLocation(modId, "keybind/" + safeName);
                if (!ALL_FOUND_ACTIONS.contains(id)) ALL_FOUND_ACTIONS.add(id);
                EXTERNAL_KEYBIND_MAP.put(id.toString(), mapping);
            }
        }
    }

    private static void applyHideFilter() {
        for (ResourceLocation loc : ALL_FOUND_ACTIONS) {
            if (!HIDDEN_ACTIONS.contains(loc.toString())) {
                CALCULATED_ACTIONS_CACHE.add(loc);
            }
        }
    }

    private static void fixGhostSlots() {
        for (int i = 1; i <= 3; i++) {
            String currentId = CLIENT_SLOTS[i];
            if (!currentId.isEmpty()) {
                ResourceLocation loc = ResourceLocation.tryParse(currentId);
                if (loc == null || !CALCULATED_ACTIONS_CACHE.contains(loc)) {
                    CLIENT_SLOTS[i] = ""; 
                }
            }
        }
    }

    private static void applyAutoFill() {
        for (ResourceLocation actionId : CALCULATED_ACTIONS_CACHE) {
            String idStr = actionId.toString();
            if (BYPASSED_ACTIONS.contains(idStr)) continue;

            boolean isAssigned = false;
            for (int i = 1; i <= 3; i++) {
                if (CLIENT_SLOTS[i].equals(idStr)) {
                    isAssigned = true;
                    break;
                }
            }
            if (!isAssigned) {
                for (int i = 1; i <= 3; i++) {
                    if (CLIENT_SLOTS[i].isEmpty()) {
                        CLIENT_SLOTS[i] = idStr;
                        break; 
                    }
                }
            }
        }
    }

    private static String fallbackExtractModId(String category) {
        String lower = category.toLowerCase(java.util.Locale.ROOT);
        lower = lower.replace("key.categories.", "").replace("key.category.", "");
        if (lower.startsWith("key.")) lower = lower.substring(4);
        if (lower.contains(".")) return lower.split("\\.")[0];
        return lower;
    }

    // =========================================================================
    // KEY INTERCEPT LOGIK
    // =========================================================================

    public static boolean isColliding(KeyMapping mapping) {
        if (mapping == null || Minecraft.getInstance().screen != null) return false;
        if (mapping == KEY_ACTION_1 || mapping == KEY_ACTION_2 || mapping == KEY_ACTION_3) return false;
        if ("key.categories.actionbar".equals(mapping.getCategory())) return false;
        
        String modId = KEYBIND_MOD_OWNERS.get(mapping);
        if (modId == null) {
            modId = fallbackExtractModId(mapping.getCategory()).replaceAll("[^a-z0-9_.-]", "");
            if (modId.isEmpty()) modId = "unknown";
        }
        String safeName = mapping.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        String idStr = modId + ":keybind/" + safeName;
        
        if (BYPASSED_ACTIONS.contains(idStr) || HIDDEN_ACTIONS.contains(idStr)) return false;

        com.mojang.blaze3d.platform.InputConstants.Key extKey = mapping.getKey();
        if (extKey.getValue() == com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue()) return false;
        
        return extKey.equals(KEY_ACTION_1.getKey()) || extKey.equals(KEY_ACTION_2.getKey()) || extKey.equals(KEY_ACTION_3.getKey());
    }

    public static boolean isHijacked(KeyMapping mapping) {
        for (int i = 1; i <= 3; i++) {
            String id = CLIENT_SLOTS[i];
            if (id != null && !id.isEmpty() && EXTERNAL_KEYBIND_MAP.containsKey(id)) {
                if (mapping == EXTERNAL_KEYBIND_MAP.get(id)) return true;
            }
        }
        return false;
    }

    public static boolean consumeSimulatedClick(KeyMapping mapping) {
        for (int i = 1; i <= 3; i++) {
            String id = CLIENT_SLOTS[i];
            if (id != null && !id.isEmpty() && EXTERNAL_KEYBIND_MAP.containsKey(id)) {
                if (mapping == EXTERNAL_KEYBIND_MAP.get(id)) {
                    if (SIMULATED_CLICKS[i] > 0) {
                        SIMULATED_CLICKS[i]--;
                        return true;
                    }
                    return false;
                }
            }
        }
        return false;
    }

    public static boolean isSimulatedDown(KeyMapping mapping) {
        for (int i = 1; i <= 3; i++) {
            String id = CLIENT_SLOTS[i];
            if (id != null && !id.isEmpty() && EXTERNAL_KEYBIND_MAP.containsKey(id)) {
                if (mapping == EXTERNAL_KEYBIND_MAP.get(id)) {
                    return switch(i) {
                        case 1 -> KEY_ACTION_1.isDown();
                        case 2 -> KEY_ACTION_2.isDown();
                        case 3 -> KEY_ACTION_3.isDown();
                        default -> false;
                    };
                }
            }
        }
        return false;
    }

    public static String getClientSlot(int slot) { return CLIENT_SLOTS[slot]; }
    public static List<ResourceLocation> getAvailableActions() { return CALCULATED_ACTIONS_CACHE; }
    public static List<ResourceLocation> getAllFoundActions() { return ALL_FOUND_ACTIONS; }
    
    public static void setSlotRuneId(int slot, String id) { 
        if (slot < 1 || slot > 3) return;
        BYPASSED_ACTIONS.remove(id);
        saveBypassList();
        for(int i=1; i<=3; i++) if(CLIENT_SLOTS[i].equals(id)) CLIENT_SLOTS[i] = "";
        CLIENT_SLOTS[slot] = id; 
        refreshCalculatedActions();
    }

    // =========================================================================
    // ICONS, TOOLTIPS & COOLDOWNS
    // =========================================================================

    /**
     * Ermittelt den Eingabestream für die Icon-Textur einer bestimmten Fähigkeit.
     * Dient als gemeinsame Pipeline für Grafikregistrierungen und Template-Exporte.
     */
    public static Optional<InputStream> getIconSourceStream(String idStr) {
        // 1. Zuerst prüfen wir, ob ein API-Provider ein Custom-Icon bereitstellt
        for (ActionDataProvider provider : DATA_PROVIDERS) {
            ResourceLocation icon = provider.getIcon(idStr);
            if (icon != null) {
                try {
                    var res = Minecraft.getInstance().getResourceManager().getResource(icon);
                    if (res.isPresent()) return Optional.of(res.get().open());
                } catch (Exception ignored) {}
            }
        }

        ResourceLocation id = ResourceLocation.tryParse(idStr);
        if (id == null) return Optional.empty();

        if (id.getPath().startsWith("keybind/")) {
            String modId = id.getNamespace();
            String safeName = id.getPath().replace("keybind/", "");
            
            // Override-Textur aus Resourcepacks prüfen
            ResourceLocation override = new ResourceLocation(ActionbarMod.MODID, "textures/gui/keybinds/" + modId + "." + safeName + ".png");
            try {
                var resourceOpt = Minecraft.getInstance().getResourceManager().getResource(override);
                if (resourceOpt.isPresent()) return Optional.of(resourceOpt.get().open());
            } catch (Exception ignored) {}

            // Mod-Container-Logo prüfen
            Optional<? extends ModContainer> modOpt = ModList.get().getModContainerById(modId);
            if (modOpt.isPresent()) {
                ModContainer mod = modOpt.get();
                Optional<String> logoOpt = mod.getModInfo().getLogoFile();
                if (logoOpt.isPresent()) {
                    try {
                        Path path = mod.getModInfo().getOwningFile().getFile().findResource(logoOpt.get());
                        if (Files.exists(path)) return Optional.of(Files.newInputStream(path));
                    } catch (Exception ignored) {}
                }
            }

            // KORREKTUR: Wenn kein Mod-Logo existiert, greift das Spiel-HUD auf getModLogo() zurück.
            // Dies nutzt ein Fallback basierend auf "modId:keybind/logo_extractor".
            // Damit Ingame-HUD und Exportierte Vorlagen-PNGs 100% übereinstimmen, nutzen wir denselben Identifier!
            String extractorId = modId + ":keybind/logo_extractor";
            int iconIndex = (Math.abs(extractorId.hashCode()) % 34) + 1;
            String resourcePath = "/assets/actionbar/textures/gui/action_generic_" + iconIndex + ".png";
            return Optional.ofNullable(ActionSystem.class.getResourceAsStream(resourcePath));
        }

        // Standard generisches Fallback für sonstige Aktionen (nicht Keybinds)
        int iconIndex = (Math.abs(idStr.hashCode()) % 34) + 1;
        String resourcePath = "/assets/actionbar/textures/gui/action_generic_" + iconIndex + ".png";
        return Optional.ofNullable(ActionSystem.class.getResourceAsStream(resourcePath));
    }

    private static ResourceLocation getModLogo(String modId) {
        if (MOD_LOGO_CACHE.containsKey(modId)) return MOD_LOGO_CACHE.get(modId);
        
        Optional<InputStream> streamOpt = getIconSourceStream(modId + ":keybind/logo_extractor");
        if (streamOpt.isPresent()) {
            try (InputStream is = streamOpt.get()) {
                NativeImage image = NativeImage.read(is);
                ResourceLocation loc = new ResourceLocation(ActionbarMod.MODID, "modlogo/" + modId);
                Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(image));
                MOD_LOGO_CACHE.put(modId, loc);
                return loc;
            } catch (Exception ignored) {}
        }
        MOD_LOGO_CACHE.put(modId, null);
        return null;
    }

    public static ResourceLocation getActionIcon(String idStr) {
        for (ActionDataProvider provider : DATA_PROVIDERS) {
            ResourceLocation icon = provider.getIcon(idStr);
            if (icon != null) return icon;
        }

        ResourceLocation id = ResourceLocation.tryParse(idStr);
        if (id != null && id.getPath().startsWith("keybind/")) {
            String cacheKey = id.toString();
            if (SPECIFIC_ICON_CACHE.containsKey(cacheKey)) return SPECIFIC_ICON_CACHE.get(cacheKey);

            String modId = id.getNamespace();
            String safeName = id.getPath().replace("keybind/", "");
            ResourceLocation override = new ResourceLocation(ActionbarMod.MODID, "textures/gui/keybinds/" + modId + "." + safeName + ".png");
            
            if (Minecraft.getInstance().getResourceManager().getResource(override).isPresent()) {
                SPECIFIC_ICON_CACHE.put(cacheKey, override);
                return override;
            }

            ResourceLocation modLogo = getModLogo(modId);
            if (modLogo != null) {
                SPECIFIC_ICON_CACHE.put(cacheKey, modLogo);
                return modLogo;
            }
            SPECIFIC_ICON_CACHE.put(cacheKey, null);
        }
        
        int iconIndex = (Math.abs(idStr.hashCode()) % 34) + 1;
        return new ResourceLocation(ActionbarMod.MODID, "textures/gui/action_generic_" + iconIndex + ".png");
    }

    public static void setExternalCooldown(String id, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            if (ticks <= 0) COOLDOWN_EXPIRY_MAP.remove(id);
            else setCooldownExpiry(id, mc.level.getGameTime() + ticks);
        }
    }
    
    private static void setCooldownExpiry(String id, long gameTime) {
        COOLDOWN_EXPIRY_MAP.put(id, gameTime);
    }

    public static int getActionCooldown(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (COOLDOWN_EXPIRY_MAP.containsKey(id) && mc.level != null) {
            long remainingTicks = COOLDOWN_EXPIRY_MAP.get(id) - mc.level.getGameTime();
            if (remainingTicks > 0) return (int) (remainingTicks / 20) + 1;
            else COOLDOWN_EXPIRY_MAP.remove(id);
        }

        for (ActionDataProvider provider : DATA_PROVIDERS) {
            int cd = provider.getCooldown(id);
            if (cd > 0) return cd;
        }
        return 0;
    }

    public static List<Either<FormattedText, TooltipComponent>> getActionTooltip(String id) {
        for (ActionDataProvider provider : DATA_PROVIDERS) {
            int level = ACTION_LEVEL_CACHE.getOrDefault(new ResourceLocation(id), 1);
            List<Either<FormattedText, TooltipComponent>> tp = provider.getTooltip(id, level);
            if (tp != null && !tp.isEmpty()) return tp;
        }

        List<Either<FormattedText, TooltipComponent>> tooltip = new ArrayList<>();
        if (EXTERNAL_KEYBIND_MAP.containsKey(id)) {
            KeyMapping mapping = EXTERNAL_KEYBIND_MAP.get(id);
            tooltip.add(Either.left((FormattedText) Component.translatable(mapping.getName()).withStyle(ChatFormatting.GOLD)));
            
            String detailsKey = mapping.getName() + ".details";
            if (net.minecraft.client.resources.language.I18n.exists(detailsKey)) {
                tooltip.add(Either.left((FormattedText) Component.translatable(detailsKey).withStyle(ChatFormatting.GRAY)));
            }
            
            ResourceLocation resId = ResourceLocation.tryParse(id);
            String modName = resId != null ? resId.getNamespace() : "Unbekannt";

            if (HIDDEN_ACTIONS.contains(id)) {
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.hidden").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.unhide_hint").withStyle(ChatFormatting.GRAY)));
            } else if (BYPASSED_ACTIONS.contains(id)) {
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.bypassed").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.hijack_hint").withStyle(ChatFormatting.GRAY)));
            } else {
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.hijacked").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
                tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.mod_origin", modName).withStyle(ChatFormatting.DARK_GRAY)));
                if (net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
                    tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.hide_hint").withStyle(ChatFormatting.RED)));
                } else {
                    tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.bypass_hint").withStyle(ChatFormatting.RED)));
                }
            }
            return tooltip;
        }

        ResourceLocation resId = ResourceLocation.tryParse(id);
        String name = resId != null ? resId.getPath().substring(resId.getPath().lastIndexOf('/') + 1) : id;
        String mod = resId != null ? resId.getNamespace() : "Unbekannt";
        tooltip.add(Either.left((FormattedText) Component.literal(name).withStyle(ChatFormatting.GOLD)));
        tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.hijacked").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
        tooltip.add(Either.left((FormattedText) Component.translatable("tooltip.actionbar.mod_origin", mod).withStyle(ChatFormatting.DARK_GRAY)));

        return tooltip;
    }

    public static String getKeyName(int slot) {
        if (KEY_ACTION_1 == null) return "?"; 
        return switch(slot) {
            case 1 -> KEY_ACTION_1.getTranslatedKeyMessage().getString();
            case 2 -> KEY_ACTION_2.getTranslatedKeyMessage().getString();
            case 3 -> KEY_ACTION_3.getTranslatedKeyMessage().getString();
            default -> "?";
        };
    }

    // =========================================================================
    // EVENT HANDLERS
    // =========================================================================

    @Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
    public static class WorldConnectionEvents {
        @SubscribeEvent
        public static void onJoinWorld(ClientPlayerNetworkEvent.LoggingIn event) {
            Minecraft.getInstance().tell(ActionSystem::refreshCalculatedActions);
        }
        @SubscribeEvent
        public static void onDimensionChange(ClientPlayerNetworkEvent.Clone event) {
            Minecraft.getInstance().tell(ActionSystem::refreshCalculatedActions);
        }
    }

    @Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
    public static class ScreenEvents {
        @SubscribeEvent
        public static void onScreenClose(ScreenEvent.Closing event) {
            Minecraft.getInstance().tell(ActionSystem::refreshCalculatedActions);
        }
    }

    @Mod.EventBusSubscriber(modid = ActionbarMod.MODID, value = Dist.CLIENT)
    public static class InputHandler {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || mc.player == null) return;
            
            if (KEY_ACTION_1.consumeClick()) trigger(1);
            if (KEY_ACTION_2.consumeClick()) trigger(2);
            if (KEY_ACTION_3.consumeClick()) trigger(3);
        }
    }

    public static void trigger(int slot) {
        String id = CLIENT_SLOTS[slot];
        if (id != null && !id.isEmpty()) {
            if (EXTERNAL_KEYBIND_MAP.containsKey(id)) {
                SIMULATED_CLICKS[slot]++;
                return;
            }
            for (ActionTriggerHandler handler : TRIGGER_HANDLERS) {
                if (handler.onTrigger(id, slot)) return;
            }
        }
    }
}