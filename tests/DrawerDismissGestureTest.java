package com.syu.launcher.dualpane;
public final class DrawerDismissGestureTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        DrawerDismissGesture g=new DrawerDismissGesture(8,64);
        g.down(100,100);check(!g.move(102,103));check(!g.up(102,103));
        g.down(100,100);check(g.move(103,120));check(g.up(105,180));
        g.down(100,100);check(g.move(100,120));check(!g.up(100,150));
        g.down(100,100);check(!g.move(70,101));check(!g.move(70,220));check(!g.up(70,220));
        g.down(100,100);check(!g.move(100,70));check(!g.up(100,0));
        g.down(100,100);check(!g.move(140,140));check(!g.up(200,200));
        g.down(100,100);check(g.move(100,130));g.cancel();check(!g.move(100,220));check(!g.up(100,220));
        g.down(100,100);check(g.move(100,130));check(!g.up(100,90));
        System.out.println("DrawerDismissGestureTest PASS: downward, short, reversed, horizontal, diagonal, upward, canceled/multitouch");
    }
}
