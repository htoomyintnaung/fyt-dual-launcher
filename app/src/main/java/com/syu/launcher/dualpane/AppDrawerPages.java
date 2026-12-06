package com.syu.launcher.dualpane;

/** Grid and page-selection policy, independent of Android views. */
final class AppDrawerPages {
    static final int ICON_DP=119,PICKER_ICON_DP=88,LABEL_DP=40;
    static int iconDp(int pane){return pane<0?ICON_DP:PICKER_ICON_DP;}
    static int columns(int widthDp){return Math.max(1,Math.min(7,widthDp/160));}
    // Frame + label + 8dp gap + 12dp vertical padding.
    static int rows(int heightDp){return rows(heightDp,-1);}
    static int rows(int heightDp,int pane){return Math.max(1,Math.min(3,heightDp/(iconDp(pane)+LABEL_DP+20)));}
    static int count(int apps,int capacity){return Math.max(1,(Math.max(0,apps)+Math.max(1,capacity)-1)/Math.max(1,capacity));}
    static int clamp(int page,int pages){return Math.max(0,Math.min(Math.max(1,pages)-1,page));}
    static int swipe(int start,float distance,float velocity,int width,int pages){
        if(width<=0)return clamp(start,pages);
        // One gesture advances one page, even when flung quickly.
        int move=Math.abs(distance)>width*.16f? (distance<0?1:-1)
            :Math.abs(distance)>12&&Math.abs(velocity)>500? (velocity<0?1:-1):0;
        return clamp(start+move,pages);
    }
}
