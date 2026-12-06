package com.syu.launcher.dualpane;

/** Raw channels, NOT vendor voice commands or stitched view indices. */
final class DirectCameraSpec {
    static String defaultId(int direction) {
        switch(direction){case 1:return "5";case 2:return "6";case 5:return "4";case 6:return "3";default:throw new IllegalArgumentException("No camera selected");}
    }
    static boolean validId(String id) {return id!=null&&id.matches("[0-9]{1,2}")&&Integer.parseInt(id)<64;}
    static String name(int direction) {
        switch(direction){case 1:return "Front";case 2:return "Rear";case 5:return "Left";case 6:return "Right";default:return "Off";}
    }
    // Prefer a usable HD stream; don't assume every HAL supports 1280x720.
    static long score(int w,int h) {
        if(w<=0||h<=0)return Long.MAX_VALUE;
        return Math.abs((long)w*h-1280L*720)+Math.abs((long)w*9-(long)h*16)*1000
            +(w>1920||h>1080?100000000L:0);
    }
}
