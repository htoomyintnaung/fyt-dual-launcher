package com.syu.launcher.dualpane;
import java.util.*;

/** Pure state logic. Only exact, current launch cookies can claim new tasks. */
final class PaneRouter<K> {
    private final Map<K,Integer> pending=new HashMap<>();
    private final Map<Integer,Integer> owners=new HashMap<>();
    private final Set<Integer> preexisting=new HashSet<>();
    void baseline(int id){preexisting.add(id);}
    void begin(int pane,K cookie){check(pane);cancel(pane);pending.put(Objects.requireNonNull(cookie),pane);}
    void cancel(int pane){pending.values().removeIf(p->p==pane);}
    int owner(int id){return owners.getOrDefault(id,-1);}
    int claim(int id,List<K> cookies){
        if(preexisting.contains(id))return -1;
        if(owners.containsKey(id))return owners.get(id);
        for(int i=cookies.size()-1;i>=0;i--){
            Integer pane=pending.get(cookies.get(i));
            if(pane!=null){
                // One live task per pane; never replace another task implicitly.
                if(owners.containsValue(pane))return -1;
                cancel(pane);owners.put(id,pane);return pane;
            }
        }
        return -1;
    }
    void vanished(int id){owners.remove(id);}
    void clear(){pending.clear();owners.clear();preexisting.clear();}
    static int clampSplit(int percent){return Math.max(35,Math.min(65,percent));}
    private static void check(int p){if(p<0||p>1)throw new IllegalArgumentException("pane");}
}
