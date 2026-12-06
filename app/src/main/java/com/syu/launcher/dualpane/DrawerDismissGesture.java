package com.syu.launcher.dualpane;

/** Locks direction before claiming a drag, so paging cannot become dismissal. */
final class DrawerDismissGesture {
    private final float slop,distance;
    private float x,y;
    private int direction; // 0 undecided, 1 downward, 2 other/canceled
    DrawerDismissGesture(float slop,float distance){this.slop=slop;this.distance=distance;}
    void down(float x,float y){this.x=x;this.y=y;direction=0;}
    boolean move(float x,float y){
        float dx=Math.abs(x-this.x),dy=y-this.y;
        if(direction==0&&Math.max(dx,Math.abs(dy))>slop){
            if(dy>dx*1.4f)direction=1;
            else if(dx>Math.abs(dy)*1.2f||dy<0)direction=2;
        }
        return direction==1;
    }
    boolean up(float x,float y){boolean close=direction==1&&y-this.y>=distance&&y-this.y>Math.abs(x-this.x)*1.4f;cancel();return close;}
    void cancel(){direction=2;}
}
