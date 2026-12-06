package com.syu.launcher.dualpane;
public class AppDrawerPagesTest {
    static int checks;
    static void eq(int expected,int actual){checks++;if(expected!=actual)throw new AssertionError(expected+" != "+actual);}
    public static void main(String[] args){
        eq(7,AppDrawerPages.columns(1232));eq(4,AppDrawerPages.columns(650));eq(1,AppDrawerPages.columns(0));
        eq(1,AppDrawerPages.rows(326));eq(3,AppDrawerPages.rows(700));eq(1,AppDrawerPages.rows(10));
        eq(1,AppDrawerPages.rows(357));eq(2,AppDrawerPages.rows(358));
        eq(Math.round(88*1.35f),AppDrawerPages.iconDp(-1));
        eq(88,AppDrawerPages.iconDp(0));eq(88,AppDrawerPages.iconDp(1));
        eq(2,AppDrawerPages.rows(296,0));eq(2,AppDrawerPages.rows(326,1));
        for(int width=0;width<=2000;width++)eq(Math.max(1,Math.min(7,width/160)),AppDrawerPages.columns(width));
        for(int capacity=1;capacity<=21;capacity++)for(int apps=0;apps<=300;apps++){
            eq(Math.max(1,(apps+capacity-1)/capacity),AppDrawerPages.count(apps,capacity));
        }
        eq(1,AppDrawerPages.count(0,0));
        eq(0,AppDrawerPages.clamp(-1,3));eq(2,AppDrawerPages.clamp(99,3));
        eq(1,AppDrawerPages.swipe(0,-250,0,1000,3));eq(0,AppDrawerPages.swipe(1,250,0,1000,3));
        eq(1,AppDrawerPages.swipe(0,-30,-1000,1000,3));
        eq(0,AppDrawerPages.swipe(0,-5,-1000,1000,3));eq(0,AppDrawerPages.swipe(0,-100,0,1000,3));
        eq(2,AppDrawerPages.swipe(2,-500,-3000,1000,3));eq(0,AppDrawerPages.swipe(0,500,3000,1000,3));
        eq(0,AppDrawerPages.swipe(0,-500,-3000,1000,1));eq(0,AppDrawerPages.swipe(0,-500,-3000,0,3));
        System.out.println("AppDrawerPagesTest: "+checks+" checks passed");
    }
}
