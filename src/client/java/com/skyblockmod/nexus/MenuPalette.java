package com.skyblockmod.nexus;

/** Independent menu palette; no Minecraft dependencies in contrast helpers. */
record MenuPalette(int background,int panel,int border,int accent,int selected,int text,int muted) {
    static MenuPalette from(Nexus.Theme t){return new MenuPalette(Nexus.color(t.menuBackground),Nexus.color(t.menuPanel),Nexus.color(t.menuBorder),Nexus.color(t.menuAccent),Nexus.color(t.menuSelected),Nexus.color(t.menuText),Nexus.color(t.menuMuted));}
    static final String[] KEYS={"menuBackground","menuPanel","menuBorder","menuAccent","menuSelected","menuText","menuMuted"};
    enum Preset {
        FOREST("Forest", "#101812","#18221A","#64735A","#A4AE83","#3E5140","#E1E5CE","#A7B39A"),
        OBSIDIAN("Obsidian", "#131313","#232323","#766747","#D4B477","#494131","#E8DDC5","#B8AD97"),
        ARCANE("Arcane", "#171221","#292138","#75618F","#C1A5E9","#493760","#E5DCF4","#B9ABCE"),
        CRIMSON("Crimson", "#211414","#382323","#805C51","#D9A178","#59342D","#F0DDD1","#C9AFA5"),
        TWILIGHT("Twilight", "#1C202A","#242631","#6F6BA9","#9093B5","#4A3A61","#C6C8E0","#8485B1"),
        CUSTOM("Custom");
        final String label; private final String[] colors;
        Preset(String label,String... colors){this.label=label;this.colors=colors;}
        java.util.Map<String,Object> changes(){var result=new java.util.LinkedHashMap<String,Object>();result.put("menuPreset",label);for(int i=0;i<colors.length;i++)result.put(KEYS[i],colors[i]);return result;}
        boolean matches(MenuPalette p){if(this==CUSTOM)return false;return p.equals(new MenuPalette(Nexus.color(colors[0]),Nexus.color(colors[1]),Nexus.color(colors[2]),Nexus.color(colors[3]),Nexus.color(colors[4]),Nexus.color(colors[5]),Nexus.color(colors[6])));}
        static Preset current(Nexus.Theme t){if("Custom".equals(t.menuPreset))return CUSTOM;var p=from(t);for(var option:values())if(option.matches(p)&&("Auto".equals(t.menuPreset)||option.label.equals(t.menuPreset)))return option;return CUSTOM;}
        static boolean valid(String name){if("Auto".equals(name))return true;for(var option:values())if(option.label.equals(name))return true;return false;}
    }
    static double luminance(int rgb){return .2126*linear((rgb>>16)&255)+.7152*linear((rgb>>8)&255)+.0722*linear(rgb&255);}
    private static double linear(int v){double x=v/255.0;return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int readable(int ink,int surface){if(contrast(ink,surface)>=4.5)return ink;return contrast(0xffffffff,surface)>=contrast(0xff000000,surface)?0xffffffff:0xff000000;}
}
