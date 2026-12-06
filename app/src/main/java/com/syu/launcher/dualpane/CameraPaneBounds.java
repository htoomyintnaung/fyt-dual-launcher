package com.syu.launcher.dualpane;

/** FourCamera2 converts POS_Y from bottom-origin back to a top-origin window Y. */
final class CameraPaneBounds {
    /** Native vendor PIP uses 640x360. Letterbox, never stretch to a tall pane. */
    static int[] fitRequest(int x,int y,int width,int height,int screenWidth,int screenHeight){
        if(request(x,y,width,height,screenWidth,screenHeight)==null)return null;
        int unit=Math.min(width/16,height/9)&~1; // even dimensions for camera surfaces
        if(unit<2)return null;
        int w=unit*16,h=unit*9;
        return request(x+(width-w)/2,y+(height-h)/2,w,h,screenWidth,screenHeight);
    }
    static int[] request(int x,int y,int width,int height,int screenWidth,int screenHeight){
        if(x<0||y<0||width<=0||height<=0||screenWidth<=0||screenHeight<=0
            ||(long)x+width>screenWidth||(long)y+height>screenHeight)return null;
        return new int[]{x,screenHeight-y-height,width,height};
    }
}
