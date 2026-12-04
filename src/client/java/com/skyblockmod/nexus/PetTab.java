package com.skyblockmod.nexus;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Parse the active-pet widget only, not arbitrary player names or Exp Share entries. */
final class PetTab {
    private static final Pattern HEADER=Pattern.compile("(?i)^(?:Active\\s+)?Pets?\\s*:?$");
    private static final Pattern INLINE=Pattern.compile("(?i)^(?:Active\\s+)?Pet\\s*:\\s*(.+)$");
    private static final Pattern NAME=Pattern.compile("(?i)^\\[Lv(?:l)?\\s*(\\d+)\\]\\s+(.+)$");
    private static final String NUM="([0-9,.]+[kKmMbB]?)";
    private static final Pattern XP=Pattern.compile("(?i)^(?:(Total|Next(?: Level)?)\\s+)?(?:Pet\\s+)?(?:XP|EXP|Experience)\\s*:\\s*"+NUM+"(?:\\s*/\\s*"+NUM+")?$");
    private static final Pattern POSTFIX=Pattern.compile("(?i)^"+NUM+"\\s*/\\s*"+NUM+"\\s+(?:XP|EXP|Experience)(?:\\s*\\([0-9.]+%\\))?$");
    record Data(String name,int level,String item,double total,double cap,double next,double nextCap,double reported,double tolerance,boolean none){}
    static Data parse(List<String> rows){
        Data result=null;
        for(int i=0;i<rows.size();i++){
            String head=AxeLore.clean(rows.get(i)),nameLine="";int j=i+1;
            var inline=INLINE.matcher(head);
            if(inline.matches())nameLine=inline.group(1);
            else if(HEADER.matcher(head).matches()&&j<rows.size())nameLine=AxeLore.clean(rows.get(j++));
            else continue;
            if(nameLine.equalsIgnoreCase("None")||nameLine.equalsIgnoreCase("No pet summoned")||nameLine.equalsIgnoreCase("No active pet"))return new Data("",0,"",-1,-1,-1,-1,-1,0,true);
            var m=NAME.matcher(nameLine);if(!m.matches())continue;
            int level;try{level=Integer.parseInt(m.group(1));}catch(NumberFormatException e){continue;}
            if(level<1||level>200)continue;
            String name=m.group(2).strip(),item="";double total=-1,cap=-1,next=-1,nextCap=-1,reported=-1,tolerance=0;
            // Only adjacent, recognized fields belong to this widget.
            for(int k=j;k<rows.size()&&k<j+5;k++){
                String line=AxeLore.clean(rows.get(k)),lower=line.toLowerCase(Locale.ROOT);
                if(lower.startsWith("held item:")||lower.startsWith("pet item:")){item=line.substring(line.indexOf(':')+1).strip();continue;}
                var postfix=POSTFIX.matcher(line);
                if(postfix.matches()){
                    double n=PetLore.number(postfix.group(1)),den=PetLore.number(postfix.group(2));
                    double tol=PetCurve.tolerance(postfix.group(2));
                    if(n>=0&&den>0&&n<=den+tol){next=n;nextCap=den;tolerance=tol;}
                    continue;
                }
                var xp=XP.matcher(line);if(!xp.matches())break;
                double n=PetLore.number(xp.group(2)),den=xp.group(3)==null?-1:PetLore.number(xp.group(3));String kind=xp.group(1);
                if(n<0||den==0)continue;
                if(kind!=null&&kind.equalsIgnoreCase("total")){total=n;cap=den;}
                else if(den>0&&n<=den+PetCurve.tolerance(xp.group(3))){next=n;nextCap=den;tolerance=PetCurve.tolerance(xp.group(3));}
                else reported=n;
            }
            if(result!=null)return null; // ambiguous multiple pet widgets
            result=new Data(name,level,item,total,cap,next,nextCap,reported,tolerance,false);
        }
        return result;
    }
}
