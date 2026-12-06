package com.syu.launcher.dualpane;

/** Read-only Main/134 signal policy. Commands are the vendor's four guarded directions. */
final class TurnCameraPolicy {
    static final int[] COMMANDS={0,1,2,5,6};
    static final String[] NAMES={"Off","Front · stock angle","Rear · stock angle","Left · stock angle","Right · stock angle"};
    static final long OFF_DELAY=1200,MAX_AGE=30000;
    int left,right;
    private int direction=-1,lastTurn;
    private long seen=-1,offSince=-1;
    private boolean suppressed;
    static int direction(int flags){
        if((flags&131072)!=0)return -2;
        boolean l=(flags&4096)!=0,r=(flags&8192)!=0;
        if(l&&r)return 3;if(l)return 1;if(r)return 2;
        return (flags&65536)!=0?0:-1;
    }
    static boolean allowed(int command){for(int c:COMMANDS)if(c==command)return true;return false;}
    static String name(int command){for(int i=0;i<COMMANDS.length;i++)if(COMMANDS[i]==command)return NAMES[i];return "Off";}
    void configure(int l,int r){left=allowed(l)?l:0;right=allowed(r)?r:0;}
    void update(int flags,long now){
        direction=direction(flags);seen=now;
        if(direction==0){if(offSince<0)offSince=now;}
        else{offSince=-1;if(direction==1||direction==2)lastTurn=direction;else lastTurn=0;}
    }
    void clear(){direction=-1;lastTurn=0;seen=-1;offSince=-1;suppressed=false;}
    void suppress(){suppressed=true;}
    boolean reversing(){return direction==-2;}
    int desired(long now){
        if(seen<0||now<seen||now-seen>MAX_AGE)return 0;
        if(direction==0&&offSince>=0&&now-offSince>=OFF_DELAY){suppressed=false;lastTurn=0;return 0;}
        if(suppressed||direction<0||direction==3)return 0;
        int side=direction==0?lastTurn:direction;
        return side==1?left:side==2?right:0;
    }
}
