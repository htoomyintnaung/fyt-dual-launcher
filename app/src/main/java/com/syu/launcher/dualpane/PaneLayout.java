package com.syu.launcher.dualpane;

/** Content-area layout; expanding never replaces or relaunches a hosted task. */
final class PaneLayout {
    int split;
    int expanded=-1;
    boolean musicVideo=true;
    PaneLayout(int savedSplit){split=PaneRouter.clampSplit(savedSplit);}
    void focus(int pane){check(pane);expanded=-1;split=pane==0?65:35;musicVideo=pane==0;}
    void full(int pane){check(pane);expanded=pane;}
    void equal(){expanded=-1;split=50;musicVideo=false;}
    void restore(){expanded=-1;}
    boolean shown(int pane){check(pane);return expanded<0||expanded==pane;}
    boolean selected(int pane){check(pane);return expanded>=0?expanded==pane:musicVideo?pane==0:(pane==0?split>50:split<50);}
    int musicWidth(int availableWidth,int contentHeight,int minimumNavigationWidth){
        int width=Math.max(0,availableWidth);
        if(!musicVideo)return Math.round(width*split/100f);
        // Preserve a usable map pane on screens too narrow for a full-height 16:9 video.
        int reserve=Math.min(width/2,Math.max(0,minimumNavigationWidth));
        return Math.min(width-reserve,Math.max(0,(int)Math.round(Math.max(0,contentHeight)*16d/9d)));
    }
    private static void check(int pane){if(pane<0||pane>1)throw new IllegalArgumentException("pane");}
}
