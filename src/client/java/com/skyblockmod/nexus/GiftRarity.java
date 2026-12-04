package com.skyblockmod.nexus;
import java.util.*;
/** Base loot chances, not personalized odds. Unknown items stay ahead of guaranteed loot but behind known rares. */
final class GiftRarity {
    static String key(String name){
        String n=RewardParser.clean(name).toLowerCase(Locale.ROOT).replace('_',' ').replace('’','\'').replaceAll("\\s+"," ").strip();
        n=n.replaceFirst("(?i)\\s*(?:\\[(?:rare|legendary|rare loot|legendary loot)\\]|\\((?:rare loot|legendary loot)\\))$", "").strip();
        return switch(n){case "stretching stick"->"stretching sticks";case "deep roots"->"deep root";default->n;};
    }
    static double chance(RewardParser.Reward r,String tree){
        if(r.mangoDye())return 0;
        if(r.kind()!=RewardParser.Kind.ITEM)return 200;
        if(Double.isFinite(r.reportedChance())&&r.reportedChance()>=0&&r.reportedChance()<=100)return r.reportedChance();
        String n=key(r.name());boolean fig="fig".equals(tree), mangrove="mangrove".equals(tree),helix="helix".equals(tree);
        if(n.contains("fading")&&n.contains("rune")||n.equals("forest's favor"))return .02;
        if(n.contains("foraging exp boost")&&n.contains("epic"))return .025;
        if(n.equals("tree the fish"))return .05;
        if(n.equals("chameleon shard"))return helix?.1:.08;
        if(n.equals("hummingbird shard"))return fig?.15:mangrove?.25:.3;
        if(n.contains("missile i"))return fig?.15:.2;
        if(n.contains("first impression i"))return fig?.25:.4;
        if(n.contains("karma i"))return .2;
        if(n.contains("foraging wisdom booster"))return fig?.3:.5;
        if(n.contains("sweep booster"))return fig?.5:1;
        if(n.equals("signal enhancer"))return 1; // conservative end of conditional range
        if(n.equals("deep root"))return 4;
        if(n.equals("stretching sticks"))return 10;
        if(n.equals("tender wood")||n.equals("vinesap")||n.equals("helix log")||n.equals("enchanted helix log"))return 100;
        return 90; // unknown: no claimed probability, conservative ordering
    }
    static List<RewardParser.Reward> order(List<RewardParser.Reward> input,String tree){var result=new ArrayList<>(input);result.sort(Comparator.comparingDouble(r->chance(r,tree)));return List.copyOf(result);}
}
