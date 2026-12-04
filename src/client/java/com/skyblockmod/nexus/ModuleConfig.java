package com.skyblockmod.nexus;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.EnumMap;
import java.util.Objects;

/** Independent, stable module IDs. These preferences do not activate gameplay code. */
final class ModuleConfig {
    enum Module {
        AXE("foraging.axe_tracker", "Axe Tracker", "Foraging / Trackers", 5, true,
            "Helix Chopper logs and Absorb progression."),
        DRAGON("foraging.dragon_tracker", "Pet Tracker", "Foraging / Trackers", 6, true,
            "Active pet level, experience and held item."),
        TREE("foraging.tree_detector", "Tree Detector", "Foraging / Quality of Life", 7, false,
            "Helix, Fig and Mangrove marker detection."),
        PROFIT("foraging.profit_tracker", "Profit Tracker", "Foraging / Quality of Life", 13, false,
            "Planned foraging profit tracking. Not implemented yet."),
        GAMBLING("foraging.gambling", "Gambling", "Foraging / Quality of Life", 14, false,
            "Personal Tree Gift and Mango Dye celebrations.");
        final String id, label, path, description;
        final int icon;
        final boolean hud;
        Module(String id,String label,String path,int icon,boolean hud,String description){
            this.id=id;this.label=label;this.path=path;this.icon=icon;this.hud=hud;this.description=description;
        }
        static Module byIcon(int icon){for(Module m:values())if(m.icon==icon)return m;return null;}
    }
    static final class Preferences implements Cloneable {
        boolean enabled=false;
        boolean giftEnabled=true, giftHideChat=false, giftCurrency=false, giftXp=false, giftParticles=true, giftSound=false, giftRarestOnly=false, giftHelixFallback=true;
        int giftFadeIn=4,giftOpening=8,giftHold=10,giftFadeOut=5,giftScale=100,giftOpacity=90,giftX=100,giftY=5,giftVolume=35;
        int giftRed=69,giftGreen=99,giftBlue=77,giftRibbonR=212,giftRibbonG=180,giftRibbonB=118;
        boolean mangoEnabled=true,mangoSound=true,mangoParticles=true,mangoShake=true,mangoFlash=true;
        int mangoFade=5,mangoHold=35,mangoScale=125,mangoOpacity=100,mangoX=50,mangoY=20,mangoVolume=65;
        boolean trackAxeLogs=true, trackAxeAbsorb=true;
        boolean hudEnabled=true;
        boolean hudInChat=true, hudInInventory=true;
        int hudScale=100;
        int treeRange=8;
        boolean detectHelix=true, detectFig=false, detectMangrove=false;
        int treeMask(){return (detectHelix?1:0)|(detectFig?2:0)|(detectMangrove?4:0);}
        int hudOpacity=85;
        boolean hudShadow=true;
        double hudX=.04,hudY=.06;
        int hudHeightScale=-1; // -1 means follow the main scale
        int heightScale(){return hudHeightScale<0?hudScale:hudHeightScale;}
        // Style: 0 inherits global, 1 minimal, 2 ornate.
        int hudPetMode=0; // 0: next level, 1: to max
        int hudAbsorbMode=0; // 0: to max, 1: next level
        int hudStyle=0, hudPanelOpacity=65, hudBorderOpacity=85, hudPadding=6, hudSpacing=3, hudTextScale=100, hudIconSize=12, hudAlignment=0;
        boolean hudPetName=true, hudPetLevel=true, hudPetXp=true, hudPetItem=true, hudPetRate=true, hudPetEta=true;
        boolean hudTitle=true, hudLabels=true, hudProgress=true, hudIcon=true, hudPanel=true, hudBorder=true, hudShowLogs=true, hudShowAbsorb=true, hudAbsorbCount=true;
        boolean noticeEnabled=true, noticeSound=true, noticeFrame=true, noticeIcon=true, noticeTitle=true, noticeItem=false, noticeValue=true;
        int noticeDelay=2, noticeDuration=5, noticeOpacity=55, noticeVolume=45, noticeScale=100, noticeX=50, noticeY=10;
        Preferences copy(){try{return (Preferences)super.clone();}catch(CloneNotSupportedException e){throw new AssertionError(e);}}
        private static void bounds(int n,int lo,int hi){if(n<lo||n>hi)throw new IllegalArgumentException("HUD or notice setting outside allowed range");}
        void validate(){bounds(giftFadeIn,1,15);bounds(giftOpening,2,20);bounds(giftHold,5,30);bounds(giftFadeOut,1,15);bounds(giftScale,50,150);bounds(giftOpacity,10,100);bounds(giftX,0,100);bounds(giftY,0,100);bounds(giftVolume,0,100);bounds(giftRed,0,255);bounds(giftGreen,0,255);bounds(giftBlue,0,255);bounds(giftRibbonR,0,255);bounds(giftRibbonG,0,255);bounds(giftRibbonB,0,255);bounds(mangoFade,1,15);bounds(mangoHold,10,80);bounds(mangoScale,50,150);bounds(mangoOpacity,10,100);bounds(mangoX,0,100);bounds(mangoY,0,100);bounds(mangoVolume,0,100);bounds(hudPetMode,0,1);bounds(hudAbsorbMode,0,1);bounds(hudStyle,0,2);bounds(hudPanelOpacity,0,100);bounds(hudBorderOpacity,0,100);bounds(hudPadding,3,10);bounds(hudSpacing,0,5);bounds(hudTextScale,75,125);bounds(hudIconSize,8,18);bounds(hudAlignment,0,2);bounds(noticeDelay,0,10);bounds(noticeDuration,1,15);bounds(noticeOpacity,0,100);bounds(noticeVolume,0,100);bounds(noticeScale,50,150);bounds(noticeX,0,100);bounds(noticeY,0,100);if(detectFig&&detectMangrove)throw new IllegalArgumentException("Fig and Mangrove are mutually exclusive");if(treeRange<4||treeRange>12)throw new IllegalArgumentException("Tree range must be 4-12");if(!Double.isFinite(hudX)||!Double.isFinite(hudY)||hudX<0||hudX>1||hudY<0||hudY>1||(hudHeightScale!=-1&&(hudHeightScale<50||hudHeightScale>200))||hudScale<50||hudScale>200||hudOpacity<20||hudOpacity>100)throw new IllegalArgumentException("HUD setting outside allowed range");}
    }
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("skyblockmod").resolve("modules.json");
    private static final EnumMap<Module,Preferences> cache=new EnumMap<>(Module.class);
    static Preferences defaults(Module m){var p=new Preferences();if(m==Module.DRAGON){p.hudX=.96;p.hudY=.14;}return p;}
    static {for(Module m:Module.values())cache.put(m,defaults(m));}
    private static JsonObject read(String original){return original==null?new JsonObject():JsonParser.parseString(original).getAsJsonObject();}
    private static JsonObject defaultsJson(Module m){
        JsonObject d=GSON.toJsonTree(defaults(m)).getAsJsonObject();
        if(m!=Module.GAMBLING)for(String key:new java.util.ArrayList<>(d.keySet()))if(key.startsWith("gift")||key.startsWith("mango"))d.remove(key);
        if(m!=Module.TREE){d.remove("detectHelix");d.remove("detectFig");d.remove("detectMangrove");}
        if(m!=Module.DRAGON)for(String key:new java.util.ArrayList<>(d.keySet()))if(key.startsWith("hudPet"))d.remove(key);
        if(m!=Module.AXE){d.remove("trackAxeLogs");d.remove("trackAxeAbsorb");for(String key:new java.util.ArrayList<>(d.keySet()))if(key.startsWith("notice")||key.equals("hudShowLogs")||key.equals("hudShowAbsorb")||key.startsWith("hudAbsorb"))d.remove(key);}
        return d;
    }
    private static boolean migrate(JsonObject doc){
        boolean changed=false;
        for(Module m:Module.values()){
            if(!doc.has(m.id)){doc.add(m.id,new JsonObject());changed=true;}
            JsonObject entry=doc.get(m.id).getAsJsonObject();
            if(m==Module.AXE){for(String[] pair:new String[][]{{"trackAxeKarma","trackAxeAbsorb"},{"hudShowKarma","hudShowAbsorb"}})if(!entry.has(pair[1])&&entry.has(pair[0])){entry.add(pair[1],entry.get(pair[0]).deepCopy());changed=true;}}
            for(var p:defaultsJson(m).entrySet()){
                if(!entry.has(p.getKey())){entry.add(p.getKey(),p.getValue().deepCopy());changed=true;}
                else if(entry.get(p.getKey()).isJsonNull())throw new IllegalArgumentException("Null module setting");
            }
        }
        // Resolve conflicting manual edits deterministically; Fig takes precedence.
        JsonObject tree=doc.get(Module.TREE.id).getAsJsonObject();
        if(tree.get("detectFig").getAsBoolean()&&tree.get("detectMangrove").getAsBoolean()){
            tree.add("detectMangrove",GSON.toJsonTree(false));changed=true;
        }
        return changed;
    }
    private static EnumMap<Module,Preferences> decode(JsonObject doc){
        var values=new EnumMap<Module,Preferences>(Module.class);
        for(Module m:Module.values()){var p=GSON.fromJson(doc.get(m.id),Preferences.class);p.validate();if(m==Module.PROFIT)p.enabled=false;values.put(m,p);}
        return values;
    }
    private static String readFile() throws java.io.IOException{return Files.notExists(FILE)?null:Files.readString(FILE);}
    private static void write(JsonObject doc,String original) throws java.io.IOException{
        Files.createDirectories(FILE.getParent());Path temp=Files.createTempFile(FILE.getParent(),"modules-",".tmp");
        try{Files.writeString(temp,GSON.toJson(doc)+System.lineSeparator());
            if(!Objects.equals(original,readFile()))throw new java.io.IOException("Module file changed during save");
            try{Files.move(temp,FILE,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,FILE,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    static boolean reload(){try{
        String original=readFile();JsonObject doc=read(original);boolean migrated=migrate(doc);var candidate=decode(doc);
        if(migrated||original==null)write(doc,original);cache.putAll(candidate);return true;
    }catch(Exception e){LoggerFactory.getLogger("skyblockmod/nexus").warn("Keeping previous module settings",e);return false;}}
    static int treeMask(){return cache.get(Module.TREE).treeMask();}
    static int treeRange(){return cache.get(Module.TREE).treeRange;}
    static boolean enabled(Module m){return cache.get(m).enabled;}
    static Preferences get(Module m){return cache.get(m).copy();}
    /** Merge one setting, or reset one module, never unrelated configuration. */
    static boolean save(Module m,String key,Object value){
        if(m==Module.PROFIT&&"enabled".equals(key)&&Boolean.TRUE.equals(value))return false;
        // Save both mutually exclusive toggles in one atomic file update.
        if(m==Module.TREE&&Boolean.TRUE.equals(value)){
            if("detectFig".equals(key))return saveFields(m,java.util.Map.of("detectFig",true,"detectMangrove",false));
            if("detectMangrove".equals(key))return saveFields(m,java.util.Map.of("detectMangrove",true,"detectFig",false));
        }
        return saveFields(m,key==null?null:java.util.Map.of(key,value));
    }
    static boolean saveLayouts(java.util.Map<Module,Preferences> layouts){try{
        String original=readFile();JsonObject doc=read(original);migrate(doc);
        for(var change:layouts.entrySet()){var p=change.getValue();p.validate();var entry=doc.get(change.getKey().id).getAsJsonObject();if(change.getKey()==Module.GAMBLING){entry.addProperty("giftX",p.giftX);entry.addProperty("giftY",p.giftY);entry.addProperty("giftScale",p.giftScale);}else{entry.addProperty("hudX",p.hudX);entry.addProperty("hudY",p.hudY);entry.addProperty("hudScale",p.hudScale);entry.addProperty("hudHeightScale",p.hudHeightScale);}}
        var candidate=decode(doc);write(doc,original);cache.putAll(candidate);return true;
    }catch(Exception e){LoggerFactory.getLogger("skyblockmod/nexus").warn("Could not save HUD layouts",e);return false;}}
    static boolean saveLayout(Module m,Preferences p){return saveFields(m,java.util.Map.of("hudX",p.hudX,"hudY",p.hudY,"hudScale",p.hudScale,"hudHeightScale",p.hudHeightScale));}
    static boolean saveScale(Module m,int scale){return saveFields(m,java.util.Map.of("hudScale",scale,"hudHeightScale",-1));}
    private static boolean saveFields(Module m,java.util.Map<String,Object> fields){try{
        String original=readFile();JsonObject doc=read(original);migrate(doc);JsonObject entry=doc.get(m.id).getAsJsonObject();
        JsonObject defaults=defaultsJson(m);
        if(fields==null){for(var p:defaults.entrySet())entry.add(p.getKey(),p.getValue().deepCopy());}
        else for(var change:fields.entrySet()){if(!defaults.has(change.getKey()))throw new IllegalArgumentException("Unknown module setting");entry.add(change.getKey(),GSON.toJsonTree(change.getValue()));}
        var candidate=decode(doc);write(doc,original);cache.putAll(candidate);return true;
    }catch(Exception e){LoggerFactory.getLogger("skyblockmod/nexus").warn("Could not save module settings",e);return false;}}
}
