package com.skyblockmod.nexus;
import java.util.*;
final class GiftSelection {
    private GiftSelection(){}
    static RewardParser.Reward helixFallback(RewardParser.Gift gift){
        boolean helix="helix".equals(gift.tree())||gift.rewards().stream().anyMatch(r->GiftRarity.key(r.name()).equals("desert whispers"));
        if(!helix||gift.rewards().stream().anyMatch(r->r.kind()==RewardParser.Kind.ITEM))return null;
        return gift.rewards().stream().filter(r->r.kind()==RewardParser.Kind.CURRENCY&&GiftRarity.key(r.name()).equals("desert whispers")).findFirst()
            .orElseGet(()->gift.rewards().stream().filter(r->r.kind()==RewardParser.Kind.CURRENCY).findFirst().orElseGet(()->gift.rewards().stream().filter(r->r.kind()==RewardParser.Kind.EXPERIENCE).findFirst().orElse(null)));
    }
}
