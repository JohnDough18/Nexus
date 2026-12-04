package com.skyblockmod.nexus;

/** Independent artwork/HUD colors. Choosing Custom never overwrites a color. */
final class ColorPalette {
    static final String[] KEYS={"background","coreColor","borderColor","iconColor","outerColor","branchColor","particleColor","enabledModuleColor","treeLineColor","hudAccentColor","hudPanelColor","noticeAccentColor"};
    enum Preset {
        FOREST("Forest", "#101812","#29392A","#A4AE83","#D2D7B5","#53634D","#89976C","#A4AE83","#B8DC87","#B8DC87","#C4AB72","#101812","#C4AB72"),
        OBSIDIAN("Obsidian", "#131313","#30302D","#D4B477","#E8DDC5","#766747","#A08C61","#B8AD97","#F2CE86","#F2CE86","#D4B477","#131313","#D4B477"),
        ARCANE("Arcane", "#171221","#322743","#C1A5E9","#E5DCF4","#75618F","#A18ACB","#B9ABCE","#D6A4FF","#D6A4FF","#C1A5E9","#171221","#C1A5E9"),
        CRIMSON("Crimson", "#211414","#442826","#D9A178","#F0DDD1","#805C51","#B98170","#C9AFA5","#FFB17D","#FFB17D","#D9A178","#211414","#D9A178"),
        TWILIGHT("Twilight", "#1C202A","#3B324F","#6F6BA9","#9093B5","#4A3A61","#8997B2","#8485B1","#8C6595","#A6B9D4","#B4B6D8","#1C202A","#B4B6D8"),
        CUSTOM("Custom");
        final String label; private final String[] colors;
        Preset(String label,String... colors){this.label=label;this.colors=colors;}
        java.util.Map<String,Object> changes(){var result=new java.util.LinkedHashMap<String,Object>();result.put("colorPreset",label);for(int i=0;i<colors.length;i++)result.put(KEYS[i],colors[i]);return result;}
        boolean matches(Nexus.Theme t){if(this==CUSTOM)return false;String[] actual={t.background,t.coreColor,t.borderColor,t.iconColor,t.outerColor,t.branchColor,t.particleColor,t.enabledModuleColor,t.treeLineColor,t.hudAccentColor,t.hudPanelColor,t.noticeAccentColor};for(int i=0;i<actual.length;i++)if(!colors[i].equalsIgnoreCase(actual[i]))return false;return true;}
        static Preset current(Nexus.Theme t){if("Custom".equals(t.colorPreset))return CUSTOM;for(var option:values())if(option.matches(t)&&("Auto".equals(t.colorPreset)||option.label.equals(t.colorPreset)))return option;return CUSTOM;}
        static boolean valid(String name){if("Auto".equals(name))return true;for(var option:values())if(option.label.equals(name))return true;return false;}
    }
}
