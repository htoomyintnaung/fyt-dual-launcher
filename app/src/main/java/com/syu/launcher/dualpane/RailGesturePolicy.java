package com.syu.launcher.dualpane;

/** Immediate singles; only Navigation/Music combine a second tap into expansion. */
final class RailGesturePolicy {
    static final int MEDIA_SHARE=4,APPS=5;
    static boolean supportsLongPress(int item){return item==0||item==1||item==3||item==MEDIA_SHARE||item==APPS;}
    private final float touchSlopSquared,doubleSlopSquared;
    private final long doubleTimeout,longTimeout;
    private int down=-1,lastTap=-1;private float downX,downY,lastX,lastY;
    private long downAt,lastAt;private boolean held;
    RailGesturePolicy(float touchSlop,float doubleSlop,long doubleTimeout,long longTimeout){
        touchSlopSquared=touchSlop*touchSlop;doubleSlopSquared=doubleSlop*doubleSlop;
        this.doubleTimeout=doubleTimeout;this.longTimeout=longTimeout;
    }
    void down(int item,float x,float y,long time){down=item;downX=x;downY=y;downAt=time;held=false;}
    void move(int item,float x,float y){if(item!=down||distance(x,y,downX,downY)>touchSlopSquared)cancel();}
    int longPress(long time){
        if(down<0||held||time-downAt<longTimeout)return -1;
        held=true;lastTap=-1;
        return supportsLongPress(down)?action(down,2):-1;
    }
    int up(int item,float x,float y,long time){
        move(item,x,y);if(down<0)return -1;
        int result=longPress(time);
        if(!held){
            boolean twice=item<2&&lastTap==item&&time-lastAt<=doubleTimeout&&time>=lastAt&&distance(x,y,lastX,lastY)<=doubleSlopSquared;
            result=action(item,twice?1:0);
            lastTap=twice||item>=2?-1:item;lastAt=time;lastX=x;lastY=y;
        }
        down=-1;held=false;return result;
    }
    void cancel(){down=-1;lastTap=-1;held=false;}
    private static float distance(float x,float y,float a,float b){return (x-a)*(x-a)+(y-b)*(y-b);}
    private static int action(int item,int gesture){return item*3+gesture;}
}
