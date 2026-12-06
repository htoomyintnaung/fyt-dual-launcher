package com.syu.launcher.dualpane;
final class CompactPaneLayout {
    final int music,map,dashboard;
    private CompactPaneLayout(int music,int map,int dashboard){this.music=music;this.map=map;this.dashboard=dashboard;}
    static CompactPaneLayout calculate(int available,int extraGap){
        int total=Math.max(0,available),spacing=Math.min(total,Math.max(0,extraGap));
        int content=total-spacing,third=content/3,remainder=content%3;
        // Deterministic pixel rounding: all three content widths differ by <=1px.
        return new CompactPaneLayout(third+(remainder>0?1:0),third+(remainder>1?1:0),third);
    }
}
