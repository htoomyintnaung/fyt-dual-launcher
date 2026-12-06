package com.syu.launcher.dualpane;

public final class RailGesturePolicyTest {
    private static int checks;
    private static void eq(int expected,int value){checks++;if(expected!=value)throw new AssertionError("Expected "+expected+", got "+value);}
    private static RailGesturePolicy policy(){return new RailGesturePolicy(8,100,300,500);}
    private static int tap(RailGesturePolicy p,int item,long time){p.down(item,40,40,time);return p.up(item,40,40,time+40);}
    public static void main(String[] args){
        for(int row=0;row<6;row++){
            RailGesturePolicy p=policy();eq(row*3,tap(p,row,1000)); // immediate, no confirmation timer
            eq(row*3+(row<2?1:0),tap(p,row,1100));
            eq(row*3,tap(p,row,1200));
        }
        for(int first=0;first<6;first++)for(int second=0;second<6;second++)if(first!=second){
            RailGesturePolicy p=policy();eq(first*3,tap(p,first,1000));eq(second*3,tap(p,second,1100));
        }
        for(int row=0;row<6;row++){
            RailGesturePolicy p=policy();p.down(row,40,40,1000);eq(-1,p.longPress(1499));
            int expected=row==0||row==1||row==3||row==4||row==5?row*3+2:-1;
            eq(expected>=0?1:0,RailGesturePolicy.supportsLongPress(row)?1:0);
            eq(expected,p.longPress(1500));eq(-1,p.longPress(1600));eq(-1,p.up(row,40,40,1700));
            p.down(row,40,40,2000);eq(expected,p.up(row,40,40,2600)); // delayed main-thread hold callback
            eq(row*3,tap(p,row,2800));
            p.down(row,40,40,3000);p.move(row,60,40);eq(-1,p.longPress(3600));eq(-1,p.up(row,60,40,3700));
            p.down(row,40,40,4000);p.cancel();eq(-1,p.up(row,40,40,4050));
            p.down(row,40,40,5000);eq(-1,p.up((row+1)%6,40,40,5050));
        }
        RailGesturePolicy p=policy();eq(0,tap(p,0,1000));eq(0,tap(p,0,1400));
        p.down(0,240,40,1500);eq(0,p.up(0,240,40,1540)); // far away is not a double tap
        System.out.println("RailGesturePolicyTest: "+checks+" checks passed");
    }
}
