package com.syu.launcher.dualpane;

/** Density overrides are scoped to owned virtual displays, never physical displays. */
final class PaneDpi {
    static final int MIN=72,MAX=1000;
    static String key(int pane){
        if(pane!=0&&pane!=1)throw new IllegalArgumentException("Unknown pane");
        return "pane_dpi_"+pane;
    }
    static boolean valid(int dpi){return dpi>=MIN&&dpi<=MAX;}
    static int effective(int saved,int system){return valid(saved)?saved:system;}
    static int parse(String input){
        int dpi=Integer.parseInt(input.trim());
        if(!valid(dpi))throw new IllegalArgumentException("DPI must be 72–1000");
        return dpi;
    }
}
