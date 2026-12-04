package com.skyblockmod.nexus;

import java.util.Locale;
import java.util.regex.Pattern;
import com.google.gson.JsonParser;

/** Parse only observed pet information. An unknown total is not zero. */
final class PetLore {
    private static final Pattern NAME=Pattern.compile("(?i)^\\[Lv(?:l)?\\s*(\\d+)\\]\\s+(.+)$");
    private static final Pattern PROGRESS=Pattern.compile("(?i)^Progress to Level\\s+\\d+\\s*:\\s*([0-9.]+)%$");
    private static final Pattern XP=Pattern.compile("([0-9,.]+[kKmMbB]?)\\s*/\\s*([0-9,.]+[kKmMbB]?)\\s*$");
    record Reading(String name,int level,int maxLevel,String item,String identity,double xp,double maxXp,double nextXp,double nextMax,boolean active){}
    static double number(String s){try{String v=s.replace(",","").toLowerCase(Locale.ROOT);double multiplier=1;char c=v.charAt(v.length()-1);if(c=='k'||c=='m'||c=='b'){multiplier=c=='k'?1e3:c=='m'?1e6:1e9;v=v.substring(0,v.length()-1);}double n=Double.parseDouble(v)*multiplier;return Double.isFinite(n)&&n>=0?n:-1;}catch(RuntimeException e){return -1;}}
    static Reading parse(String title,Iterable<String> lore,String json){
        var n=NAME.matcher(AxeLore.clean(title));if(!n.matches())return null;int level;try{level=Integer.parseInt(n.group(1));}catch(NumberFormatException e){return null;}
        if(level<1)return null;String name=n.group(2),item="None shown",identity="",type="",tier="";double xp=-1,next=-1,nextMax=-1;boolean active=false,inactive=false,progress=false;
        for(String raw:lore){String s=AxeLore.clean(raw);String lower=s.toLowerCase(Locale.ROOT);
            if(lower.startsWith("held item:"))item=s.substring(s.indexOf(':')+1).strip();
            if(lower.contains("click to despawn")||lower.equals("currently summoned!")||lower.equals("currently active!")||lower.contains("click to unsummon"))active=true;
            if(lower.contains("click to summon"))inactive=true;
            if(PROGRESS.matcher(s).matches())progress=true;
            else if(progress){var m=XP.matcher(s);if(m.find()){next=number(m.group(1));nextMax=number(m.group(2));}progress=false;}
        }
        if(json!=null&&!json.isBlank())try{var o=JsonParser.parseString(json).getAsJsonObject();if(o.has("active"))active=o.get("active").getAsBoolean();if(o.has("exp")){double v=o.get("exp").getAsDouble();if(Double.isFinite(v)&&v>=0)xp=v;}if(o.has("type"))type=o.get("type").getAsString();if(o.has("tier"))tier=o.get("tier").getAsString();if(o.has("uuid")&&!o.get("uuid").isJsonNull())identity=o.get("uuid").getAsString();if(item.equals("None shown")&&o.has("heldItem")&&!o.get("heldItem").isJsonNull())item=o.get("heldItem").getAsString().replace('_',' ');}catch(RuntimeException ignored){}
        String key=(type.isBlank()?name:type).toUpperCase(Locale.ROOT).replace(' ','_');boolean dragon=key.equals("JADE_DRAGON")||key.equals("GOLDEN_DRAGON")||key.equals("ROSE_DRAGON");int cap=dragon?200:100;
        double max=dragon?210255385:switch(tier.toUpperCase(Locale.ROOT)){case "COMMON"->5624785;case "UNCOMMON"->8644220;case "RARE"->12626665;case "EPIC"->18608500;case "LEGENDARY","MYTHIC"->25353230;default->-1;};
        if(key.contains("WISP")||key.contains("MONTEZUMA")||key.contains("RIFT_FERRET")||key.contains("BINGO")||item.toUpperCase(Locale.ROOT).contains("TIER BOOST"))max=-1;
        return new Reading(name,level,cap,item,identity,xp,max,next,nextMax,active&&!inactive);
    }
    static String count(double n){return n<0?"--":String.format(Locale.US,"%,.0f",n);}
    static String compact(double n){if(n<0)return "--";double unit=n>=1e9?1e9:n>=1e6?1e6:n>=1e3?1e3:1;if(unit==1)return count(n);return String.format(Locale.US,"%.3f",n/unit).replaceAll("0+$","").replaceAll("\\.$","")+(unit==1e9?"B":unit==1e6?"M":"k");}
    static String eta(double xp,double cap,double rate){if(xp<0||cap<=0)return "Unknown";if(xp>=cap)return "Maxed";if(!(rate>0))return "Collecting data";double minutes=(cap-xp)/rate*60;if(!Double.isFinite(minutes)||minutes>5256000)return "Unknown";long m=(long)Math.ceil(minutes);return (m/60)+"h "+(m%60)+"m";}
}
