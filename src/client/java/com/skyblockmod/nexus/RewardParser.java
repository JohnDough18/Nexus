package com.skyblockmod.nexus;

import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;

/** Pure, bounded parser for received personal Tree Gift summaries. No inventory guesses. */
final class RewardParser {
    enum Kind { ITEM, CURRENCY, EXPERIENCE }
    record Reward(String name,long quantity,Kind kind,boolean mangoDye,double reportedChance) {
        Reward(String name,long quantity,Kind kind,boolean mangoDye){this(name,quantity,kind,mangoDye,Double.NaN);}
    }
    record Gift(long sequence,long capturedNanos,List<Reward> rewards,String tree) { Gift(long sequence,long capturedNanos,List<Reward> rewards){this(sequence,capturedNanos,rewards,"");} Gift { rewards=List.copyOf(rewards); } }
    record Result(List<Gift> gifts,List<String> diagnostics) {}
    private static final long TIMEOUT=15_000_000_000L;
    private static final Pattern HEADER=Pattern.compile("(?i)^(?:[✦✧★]\\s*)?(?:(?:helix|fig|mangrove)\\s+)?tree gifts?!?(?:\\s*[:!])?$");
    private static final Pattern SUMMARY=Pattern.compile("(?i)^\\+[0-9,]{1,12} rewards? gained!\\s*(?:\\(hover\\))?$");
    private static final Pattern LEADING=Pattern.compile("^\\+?([0-9][0-9,]{0,12})\\s*(?:[x×]\\s*|\\s+)([\\p{L}][\\p{L}0-9 '.’()\\-]{0,95})$",Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING=Pattern.compile("^([\\p{L}][\\p{L}0-9 '.’()\\-]{0,95}?)\\s+[x×]\\s*([0-9][0-9,]{0,12})$",Pattern.CASE_INSENSITIVE);
    private static final Pattern PAREN_COUNT=Pattern.compile("(?i)^(.+?)\\s*\\(\\s*(?:[x×+]|qty:\\s*)?([0-9][0-9,]{0,12})\\s*\\)$");
    private static final Pattern PLUS_COUNT=Pattern.compile("(?i)^(.+?)\\s+\\+([0-9][0-9,]{0,12})$");
    // Only these catalogued item rows may imply a single reward without a count.
    private static final Set<String> SINGLETONS=Set.of("stretching sticks","deep root","mango dye","signal enhancer","tree the fish","hummingbird shard","chameleon shard","fading white rune i","fading green rune i","fading blue rune","fading blue rune i","forest's favor","epic foraging exp boost","common sweep booster","common foraging wisdom booster","enchanted book (first impression i)","enchanted book (missile i)","enchanted book (karma i)","sweep booster","foraging wisdom booster","first impression i","missile i","karma i","fading white rune","fading green rune");
    private static final Pattern BORDER=Pattern.compile("^[▬━─═-]{5,}$");
    private static final Pattern RNG=Pattern.compile("(?i)^(?:RARE|VERY RARE|CRAZY RARE|INSANE|RNGESUS|DYE) DROP!.*$");
    private static final long SETTLE=1_000_000_000L;
    private static final Pattern BONUS_HEADER=Pattern.compile("(?i)^bonus gifts?!?:?$");
    private static final Pattern CHANCE_ROW=Pattern.compile("^(.+?)\\s*\\(\\s*([0-9]{1,3}(?:\\.[0-9]{1,12})?)\\s*%\\s*\\)$");
    private boolean open, summarized, bonusSection;
    private long lastReward;
    private final Map<String,Reward> pending=new LinkedHashMap<>();
    private final Map<String,Reward> bonuses=new LinkedHashMap<>();
    private long started, sequence;
    private String lastSummary="", tree="";
    void reset(){open=false;summarized=false;bonusSection=false;started=0;lastReward=0;lastSummary="";tree="";pending.clear();bonuses.clear();}
    private void finish(List<Gift> gifts,List<String> diag,long now){
        if(open&&summarized){
            var combined=new LinkedHashMap<>(pending);
            bonuses.forEach((k,r)->combined.merge(k,r,RewardParser::mergeReward));
            if(tree.isEmpty()&&combined.containsKey("desert whispers"))tree="helix";
            if(!combined.isEmpty()){
                gifts.add(new Gift(++sequence,now,new ArrayList<>(combined.values()),tree));
                diag.add("gift finalized: tree="+tree+" hover="+pending.values()+" bonus="+bonuses.values());
            }
        }
        reset();
    }
    Result poll(long now){
        var gifts=new ArrayList<Gift>();var diag=new ArrayList<String>();
        if(open&&(now<started||now-started>TIMEOUT||(summarized&&now-lastReward>=SETTLE)))finish(gifts,diag,now);
        return new Result(List.copyOf(gifts),List.copyOf(diag));
    }
    static String clean(String s){return s==null?"":Normalizer.normalize(s.replaceAll("(?i)§[0-9a-fk-orx]",""),Normalizer.Form.NFKC).replaceAll("[\\p{Zs}\\t]+"," ").strip();}
    static boolean summary(String line){return SUMMARY.matcher(clean(line).replaceAll("[\\p{Co}\\p{Cf}]", "").strip()).matches();}
    static boolean completeSummary(String message,Gift gift){
        String text=clean(message);if(!summary(text))return false;
        int space=text.indexOf(' ');if(space<2)return false;
        try{return Long.parseLong(text.substring(1,space).replace(",",""))==gift.rewards().size();}catch(NumberFormatException ex){return false;}
    }
    static boolean containsSummary(String message){if(message==null||message.length()>8192)return false;for(String line:message.split("\\R"))if(summary(line))return true;return false;}
    static boolean server(String address){if(address==null)return false;String host=address.strip().toLowerCase(Locale.ROOT).replaceFirst(":\\d+$","").replaceFirst("\\.$","");return host.equals("hypixel.net")||host.endsWith(".hypixel.net");}
    Result accept(String message,List<String> hover,long now){
        var gifts=new ArrayList<Gift>();var diag=new ArrayList<String>();
        if(message==null||message.length()>8192)return new Result(List.of(),List.of());
        var expired=poll(now);gifts.addAll(expired.gifts());diag.addAll(expired.diagnostics());
        for(String raw:message.split("\\R",64)){
            String line=clean(raw).replaceAll("[\\p{Co}\\p{Cf}]", "").strip();if(line.length()>240||line.isEmpty())continue;
            if(HEADER.matcher(line).matches()){if(open)finish(gifts,diag,now);open=true;summarized=false;started=now;lastSummary="";tree=treeName(line);diag.add("header: "+line);continue;}
            if(BORDER.matcher(line).matches()){if(open)finish(gifts,diag,now);continue;}
            if(BONUS_HEADER.matcher(line).matches()){
                if(open){bonusSection=true;lastReward=now;diag.add("gift bonus section");}
                continue;
            }
            if(summary(line)){
                // A generic summary alone is not proof of a Tree Gift. Require a gift header
                // in the current block or in the attached personal hover itself.
                boolean giftHover=hover.stream().filter(Objects::nonNull).filter(s->s.length()<=8192).flatMap(s->Arrays.stream(s.split("\\R",64))).map(RewardParser::clean).anyMatch(s->HEADER.matcher(s).matches());
                if(!open&&!giftHover){diag.add("unmatched summary (no gift header): "+line);for(String value:hover){if(value!=null&&!value.isBlank())diag.add("unmatched hover: "+value.replaceAll("\\R"," | "));}continue;}
                if(!open){open=true;started=now;}
                if(summarized&&!lastSummary.isEmpty()){diag.add("duplicate summary ignored");continue;}
                // Keep only one authoritative reward batch per header. A summary without
                // hover is not sealed, allowing an intact copy to be received later.
                var rows=new LinkedHashSet<String>();
                for(String value:hover){if(value==null||value.length()>8192)continue;for(String row:value.split("\\R",64)){String c=clean(row);if(c.length()<=160&&!c.isEmpty()&&rows.size()<64)rows.add(c);}}
                String fingerprint=line+rows;
                if(rows.isEmpty()){summarized=true;lastReward=now;diag.add("gift summary missing hover: "+line);continue;}
                if(fingerprint.equals(lastSummary))continue;
                lastSummary=fingerprint;summarized=true;lastReward=now;
                var rewards=new LinkedHashMap<String,Reward>();
                for(String row:rows){
                    Reward reward=parseRow(row);if(reward==null)reward=parseBonus(row);
                    if(reward==null){diag.add("unparsed hover row: "+row);continue;}
                    String key=GiftRarity.key(reward.name());
                    // Same item repeated inside a single summary can be a duplicate rendering.
                    // Retain the largest explicit count rather than guessing additive amounts.
                    rewards.merge(key,reward,(a,b)->a.quantity()>=b.quantity()?a:b);
                }
                diag.add("gift summary: "+line+" | parsed "+rewards.size()+" reward types");
                pending.putAll(rewards);
                continue;
            }
            // Exact bonus rows inside a gift block are staged until the personal summary proves ownership.
            // Outside-block announcements are diagnostic only.
            Reward bonus=open&&bonusSection?parseChanceRow(line):null;
            if(bonus==null)bonus=parseBonus(line);
            if(open&&bonus!=null){
                if(bonuses.size()<64){bonuses.merge(GiftRarity.key(bonus.name()),bonus,RewardParser::mergeReward);lastReward=now;diag.add("gift bonus row: "+line+" -> "+bonus);}
            }
            else if(bonus!=null)diag.add("gift bonus outside block (not counted): "+line);
            else if(RNG.matcher(line).matches())diag.add("RNG candidate (not counted): "+line);
            else if(open&&(line.startsWith("You helped cut")||line.matches("(?i)^A .{1,120} fell from the Tree!$"))){bonusSection=false;String found=treeName(line);if(!found.isEmpty())tree=found;diag.add("gift context: "+line);}
            else if(open&&line.matches("(?i)^(?:party|guild|co-op|from|to) >.*"))finish(gifts,diag,now);
            else if(open&&line.matches("(?i)^(?:[-+•▪►✦★]|rare\\b|legendary\\b|bonus\\b|you (?:found|received|got)\\b).*")&&!line.contains(":"))diag.add("gift unrecognized candidate: "+line);
        }
        return new Result(List.copyOf(gifts),List.copyOf(diag));
    }
    private static Reward mergeReward(Reward a,Reward b){
        Reward base=a.quantity()>=b.quantity()?a:b;
        double chance=Double.isFinite(b.reportedChance())?b.reportedChance():a.reportedChance();
        return new Reward(base.name(),base.quantity(),base.kind(),base.mangoDye(),chance);
    }
    // This accepts new item names only inside the server's explicit BONUS GIFT
    // subsection. The trailing percentage is a displayed drop chance, never a count.
    static Reward parseChanceRow(String input){
        String row=clean(input).replaceAll("[\\p{Co}\\p{Cf}]", "").strip();
        if(row.length()>160)return null;
        Matcher m=CHANCE_ROW.matcher(row);if(!m.matches())return null;
        double chance;try{chance=Double.parseDouble(m.group(2));}catch(NumberFormatException e){return null;}
        if(!Double.isFinite(chance)||chance<0||chance>100)return null;
        String name=m.group(1).strip();
        Reward r=parseRow(name);
        if(r==null){
            if(!name.matches("[\\p{L}][\\p{L}0-9 '.’()\\-]{0,95}"))return null;
            r=parseRow(name+" x1");
        }
        if(r==null||r.kind()!=Kind.ITEM)return null;
        return new Reward(r.name(),r.quantity(),r.kind(),r.mangoDye(),chance);
    }
    // Only catalogued items in an explicit reward row inside a personal gift block.
    // A public RNG announcement or a creature-spawn sentence is not proof of a drop.
    static Reward parseBonus(String input){
        String row=clean(input).replaceAll("[\\p{Co}\\p{Cf}]", "").strip();
        if(row.length()>160)return null;
        boolean marker=row.matches("(?i)^(?:[-+•▪►✦★].*|(?:RARE|LEGENDARY|BONUS) (?:LOOT|REWARD|DROP)[!:].*|(?:VERY |CRAZY |INSANE )?RARE DROP!.*|DYE DROP!.*|(?:BONUS|RARE|LEGENDARY)!.*|You (?:found|received|got) .*)");
        // Unmarked rows are accepted only if the entire parsed item is catalogued.
        if(!marker){Reward exact=parseRow(row);return exact!=null&&exact.kind()==Kind.ITEM&&SINGLETONS.contains(GiftRarity.key(exact.name()))?exact:null;}
        row=row.replaceFirst("^[-•▪►✦★]\\s*", "")
            .replaceFirst("(?i)^(?:RARE|LEGENDARY|BONUS) (?:LOOT|REWARD|DROP)[!:]\\s*", "")
            .replaceFirst("(?i)^(?:BONUS!|RARE!|LEGENDARY!)\\s*", "")
            .replaceFirst("(?i)^You (?:found|received|got) (?:an? )?", "")
            .replaceFirst("(?i)\\s*\\(\\+?[0-9,.]+%? Magic Find\\)\\s*$", "").strip();
        Reward r=parseRow(row);
        if(r==null&&row.startsWith("+"))r=parseRow(row.substring(1).strip());
        if(r==null||r.kind()!=Kind.ITEM||!SINGLETONS.contains(GiftRarity.key(r.name())))return null;
        return r;
    }
    private static String treeName(String line){var m=Pattern.compile("(?i)\\b(fig|mangrove|helix)\\s+tree\\b").matcher(line);return m.find()?m.group(1).toLowerCase(Locale.ROOT):"";}
    static Reward parseRow(String input){
        String row=clean(input).replaceAll("[\\p{Co}\\p{Cf}]", "").replaceFirst("^[-•▪►✦★]\\s*", "").replaceFirst("(?i)^x(?=[0-9])", "").strip();if(row.length()>160)return null;
        // Only explicit reward annotations within a personal gift hover are normalized.
        row=row.replaceFirst("(?i)^(?:(?:VERY |CRAZY |INSANE )?RARE|RNGESUS|DYE) DROP!\\s*", "")
               .replaceFirst("(?i)^(?:RARE LOOT|LEGENDARY LOOT|BONUS LOOT|BONUS REWARD)\\s*[:!]\\s*", "")
               .replaceFirst("(?i)\\s*\\[(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|RARE LOOT|LEGENDARY LOOT)\\]\\s*$", "")
               .replaceFirst("(?i)\\s*\\((?:RARE LOOT|LEGENDARY LOOT|GUARANTEED)\\)\\s*$", "")
               .replaceFirst("[!✦★]+$", "").strip();
        Matcher m=LEADING.matcher(row);String name,count;
        if(m.matches()){count=m.group(1);name=m.group(2).strip();}
        else {m=TRAILING.matcher(row);if(!m.matches())m=PAREN_COUNT.matcher(row);if(!m.matches())m=PLUS_COUNT.matcher(row);
            if(m.matches()){name=m.group(1).strip();count=m.group(2);}
            else if(SINGLETONS.contains(GiftRarity.key(row))){name=row;count="1";}else return null;}
        if(!name.matches("[\\p{L}][\\p{L}0-9 '.’()\\-]{0,95}"))return null;
        // Known item aliases only; retain original display names for other items.
        if(GiftRarity.key(name).equals("stretching sticks"))name="Stretching Sticks";
        if(GiftRarity.key(name).equals("deep root"))name="Deep Root";
        if(!count.matches("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)"))return null;
        long qty;try{qty=Long.parseLong(count.replace(",",""));}catch(NumberFormatException e){return null;}if(qty<=0||qty>1_000_000_000L)return null;
        String lower=name.toLowerCase(Locale.ROOT);
        if(lower.equals("rewards")||lower.equals("rewards gained")||lower.endsWith("chance")||lower.equals("magic find"))return null;
        Kind kind=lower.endsWith(" xp")||lower.endsWith(" exp")||lower.endsWith(" experience")?Kind.EXPERIENCE:lower.equals("coins")||lower.endsWith(" whispers")||lower.endsWith(" essence")||lower.equals("bits")?Kind.CURRENCY:Kind.ITEM;
        return new Reward(name,qty,kind,GiftRarity.key(name).equals("mango dye"));
    }
}
