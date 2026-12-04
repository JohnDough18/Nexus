package com.skyblockmod.nexus;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public final class Nexus {
    private static final Logger LOG = LoggerFactory.getLogger("skyblockmod/nexus");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("skyblockmod").resolve("theme.json");
    private static Theme theme = new Theme();
    private static String lastAttempt;
    private static long nextPoll;
    private static boolean registered;

    private Nexus() {}

    public static void register() {
        if (registered) return;
        registered = true;
        try {
            Files.createDirectories(FILE.getParent());
            if (Files.notExists(FILE)) writeTheme(GSON.toJsonTree(new Theme()).getAsJsonObject());
            theme();
        } catch (Exception e) {
            LOG.warn("Could not create theme file", e);
        }
        ModuleConfig.reload();
        GameData.register();
        TreeDetector.register();
        AxeTracker.register();
        PetTracker.register();
        Gambling.register();
        RewardFeed.register();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
            dispatcher.register(ClientCommands.literal("nexus").executes(command -> {
                Minecraft client = Minecraft.getInstance();
                client.execute(() -> client.gui.setScreen(new NexusScreen()));
                return 1;
            })));
    }

    static Theme theme() {
        long now = System.nanoTime();
        if (now < nextPoll) return theme;
        nextPoll = now + 500_000_000L;
        try {
            String contents = Files.readString(FILE);
            if (!Objects.equals(contents, lastAttempt)) {
                lastAttempt = contents;
                JsonObject document = JsonParser.parseString(contents).getAsJsonObject();
                JsonObject defaults = GSON.toJsonTree(new Theme()).getAsJsonObject();
                boolean migrated = false;
                for (var entry : defaults.entrySet()) {
                    if (!document.has(entry.getKey())) {
                        document.add(entry.getKey(), entry.getValue().deepCopy());
                        migrated = true;
                    } else if (document.get(entry.getKey()).isJsonNull()) {
                        throw new IllegalArgumentException("Null theme property: " + entry.getKey());
                    }
                }
                Theme candidate = GSON.fromJson(document, Theme.class);
                if (candidate == null) throw new IllegalArgumentException("Empty theme");
                candidate.validate();
                theme = candidate;
                if (migrated) {
                    // Do not overwrite a newer edit read while migration was running.
                    if (Objects.equals(Files.readString(FILE), contents)) {
                        writeTheme(document);
                        lastAttempt = Files.readString(FILE);
                    }
                }
                LOG.info("Nexus theme reloaded");
            }
        } catch (Exception e) {
            // Never replace a working theme with invalid or partially saved data.
            if (lastAttempt == null) LOG.debug("Theme not yet readable", e);
            else LOG.debug("Keeping last valid theme", e);
        }
        return theme;
    }

    /** Work on a copy for live slider previews; never mutate the last valid theme. */
    static Theme previewTheme(Theme base, String key, Object value) {
        JsonObject doc = GSON.toJsonTree(base).getAsJsonObject();
        doc.add(key, GSON.toJsonTree(value));
        Theme candidate = GSON.fromJson(doc, Theme.class);
        candidate.validate();
        return candidate;
    }

    /** Merge only the edited field into the latest file, preserving unknown properties. */
    static boolean saveTheme(String key, Object value) {
        return saveThemeChanges(key==null?java.util.Map.of():java.util.Map.of(key,value),key==null);
    }

    static boolean saveMenuPreset(MenuPalette.Preset preset){return saveThemeChanges(preset.changes(),false);}
    static boolean saveColorPreset(ColorPalette.Preset preset){return saveThemeChanges(preset.changes(),false); }
    private static boolean saveThemeChanges(java.util.Map<String,Object> edits,boolean reset){
        try {
            String original = Files.readString(FILE);
            JsonObject doc = JsonParser.parseString(original).getAsJsonObject();
            JsonObject defaults = GSON.toJsonTree(new Theme()).getAsJsonObject();
            for (var entry : defaults.entrySet()) {
                if (!doc.has(entry.getKey()) || reset)
                    doc.add(entry.getKey(), entry.getValue().deepCopy());
            }
            for(var edit:edits.entrySet()){
                if(!defaults.has(edit.getKey()))throw new IllegalArgumentException("Unknown setting: "+edit.getKey());
                doc.add(edit.getKey(),GSON.toJsonTree(edit.getValue()));
            }
            Theme candidate = GSON.fromJson(doc, Theme.class);
            for (var entry : defaults.entrySet())
                if (doc.get(entry.getKey()).isJsonNull()) throw new IllegalArgumentException("Null theme property");
            candidate.validate();
            if (!Objects.equals(original, Files.readString(FILE))) return false;
            writeTheme(doc);
            theme = candidate;
            lastAttempt = Files.readString(FILE);
            nextPoll = 0;
            return true;
        } catch (Exception e) {
            LOG.warn("Could not save Nexus theme", e);
            return false;
        }
    }

    private static void writeTheme(JsonObject document) throws java.io.IOException {
        Path temp = Files.createTempFile(FILE.getParent(), "theme-", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(document) + System.lineSeparator());
            try { Files.move(temp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }

    static final class Theme {
        int coreRadius = 46;
        int nodeRadius = 24;
        int branchLength = 118;
        double branchCurvature = 0.24;
        int animationDuration = 1000;
        double coreOpenScale = 0.5;
        double categoryIconScale = 0.8;
        double subcategoryIconScale = 0.9;
        double moduleIconScale = 0.8;
        int subtreeBranchLength = 130;
        int subtreeAnimationDuration = 650;
        boolean edgePanning = true;
        double edgeZone = 0.14;
        double panSpeed = 260;
        double cameraSmoothing = 12;
        double zoomMin = 0.45;
        double zoomMax = 1.8;
        double zoomSpeed = 0.12;
        boolean dragPanning = true;
        boolean branchGlow = true;
        int curveDetail = 24;
        double medallionHoverStrength = .28;
        double medallionOpenStrength = .18;
        double medallionGlowStrength = .42;
        // Fixed-budget ambient GUI effect (not Minecraft world particles).
        boolean particlesEnabled = true;
        int particleCount = 24;
        double particleSpeed = 8;
        double particleOpacity = .32;
        double particleSize = 1.4;
        String particleColor = "#A4AE83";
        boolean cursorShadowEnabled = true;
        int cursorShadowRadius = 52;
        double cursorShadowOpacity = .65;
        String enabledModuleColor = "#B8DC87";
        double enabledModuleStrength = .8;
        String treeLineColor = "#B8DC87";
        double treeLineWidth = 2.0;
        double treeLineStartHeight = 0.15;
        boolean hudOrnate = true;
        int hudGlobalOpacity = 100;
        int hudGlobalVolume = 100;
        String noticeAccentColor = "#C4AB72";
        String hudAccentColor = "#C4AB72";
        String hudPanelColor = "#101812";
        String branchColor = "#89976C";
        // Shared settings-menu palette; radial artwork and gameplay HUD remain independently editable.
        String menuPreset = "Auto";
        String menuBackground = "#101812";
        String menuPanel = "#18221A";
        String menuBorder = "#64735A";
        String menuAccent = "#A4AE83";
        String menuSelected = "#3E5140";
        String menuText = "#E1E5CE";
        String menuMuted = "#A7B39A";
        String colorPreset = "Auto";
        String background = "#101812";
        String coreColor = "#29392A";
        String borderColor = "#A4AE83";
        String iconColor = "#D2D7B5";
        String outerColor = "#53634D";
        void validate() {
            if (coreRadius < 16 || coreRadius > 100) throw new IllegalArgumentException("coreRadius must be 16–100");
            if (nodeRadius < 10 || nodeRadius > 48) throw new IllegalArgumentException("nodeRadius must be 10–48");
            if (branchLength < 50 || branchLength > 400) throw new IllegalArgumentException("branchLength must be 50–400");
            if (!Double.isFinite(branchCurvature) || branchCurvature < 0 || branchCurvature > 0.8) throw new IllegalArgumentException("branchCurvature must be 0–0.8");
            if (animationDuration < 100 || animationDuration > 3000) throw new IllegalArgumentException("animationDuration must be 100–3000");
            if (!Double.isFinite(coreOpenScale) || coreOpenScale < 0.25 || coreOpenScale > 1) throw new IllegalArgumentException("coreOpenScale must be 0.25–1");
            if (!Double.isFinite(categoryIconScale) || categoryIconScale < 0.5 || categoryIconScale > 1) throw new IllegalArgumentException("categoryIconScale must be 0.5–1");
            range(subcategoryIconScale, .4, 1.3, "subcategoryIconScale");
            range(moduleIconScale, .4, 1.3, "moduleIconScale");
            range(subtreeBranchLength, 60, 450, "subtreeBranchLength");
            range(subtreeAnimationDuration, 100, 3000, "subtreeAnimationDuration");
            range(edgeZone, .04, .30, "edgeZone");
            range(panSpeed, 20, 1200, "panSpeed");
            range(cameraSmoothing, 1, 40, "cameraSmoothing");
            range(zoomMin, .2, 1, "zoomMin");
            range(zoomMax, 1, 3, "zoomMax");
            range(zoomSpeed, .025, .4, "zoomSpeed");
            range(curveDetail, 8, 48, "curveDetail");
            range(medallionHoverStrength, 0, 1, "medallionHoverStrength");
            range(medallionOpenStrength, 0, 1, "medallionOpenStrength");
            range(medallionGlowStrength, 0, 1, "medallionGlowStrength");
            range(particleCount, 0, AmbientParticles.MAX_PARTICLES, "particleCount");
            range(particleSpeed, 0, 30, "particleSpeed");
            range(particleOpacity, 0, 1, "particleOpacity");
            range(particleSize, 1, 3, "particleSize");
            range(cursorShadowRadius, 12, 120, "cursorShadowRadius");
            range(cursorShadowOpacity, 0, 1, "cursorShadowOpacity");
            range(enabledModuleStrength, 0, 1, "enabledModuleStrength");
            color(enabledModuleColor);
            color(treeLineColor);
            range(treeLineWidth, 1, 6, "treeLineWidth");
            range(treeLineStartHeight, .05, 1.6, "treeLineStartHeight");
            color(particleColor);color(hudAccentColor);color(hudPanelColor);color(noticeAccentColor);
            range(hudGlobalOpacity,0,100,"hudGlobalOpacity");range(hudGlobalVolume,0,100,"hudGlobalVolume");
            if(!ColorPalette.Preset.valid(colorPreset))throw new IllegalArgumentException("Unknown color preset");
            if(!MenuPalette.Preset.valid(menuPreset))throw new IllegalArgumentException("Unknown menu preset");
            color(menuBackground);color(menuPanel);color(menuBorder);color(menuAccent);color(menuSelected);color(menuText);color(menuMuted);
            color(background); color(coreColor); color(borderColor); color(iconColor); color(outerColor); color(branchColor);
        }
    }

    private static void range(double value, double low, double high, String name) {
        if (!Double.isFinite(value) || value < low || value > high)
            throw new IllegalArgumentException(name + " out of range");
    }

    static int color(String hex) {
        if (hex == null || !hex.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Expected #RRGGBB");
        return (int)(0xFF000000L | Long.parseLong(hex.substring(1), 16));
    }
}
