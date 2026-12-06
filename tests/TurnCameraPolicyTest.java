package com.syu.launcher.dualpane;
public final class TurnCameraPolicyTest {
    static int checks;
    static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        int forward=65536,left=forward|4096,right=forward|8192,reverse=131072;
        check(TurnCameraPolicy.direction(left)==1);check(TurnCameraPolicy.direction(right)==2);
        check(TurnCameraPolicy.direction(left|right)==3);check(TurnCameraPolicy.direction(forward)==0);
        check(TurnCameraPolicy.direction(0)==-1);
        for(int flags:new int[]{reverse,reverse|left,reverse|right,reverse|left|right})check(TurnCameraPolicy.direction(flags)==-2);
        for(int l:TurnCameraPolicy.COMMANDS)for(int r:TurnCameraPolicy.COMMANDS){
            TurnCameraPolicy p=new TurnCameraPolicy();p.configure(l,r);check(p.desired(0)==0);
            p.update(left,100);check(p.desired(100)==l);
            p.update(forward,200);check(p.desired(1399)==l);check(p.desired(1400)==0);
            p.update(right,1500);check(p.desired(1500)==r);
            p.update(reverse|left,1600);check(p.desired(1600)==0);check(p.reversing());
            p.update(left|right,1700);check(p.desired(1700)==0);
            p.update(left,1800);check(p.desired(31800)==l);check(p.desired(31801)==0);
            p.suppress();p.update(right,32000);check(p.desired(32000)==0);
            p.update(forward,32100);check(p.desired(33300)==0);p.update(right,33400);check(p.desired(33400)==r);
            p.clear();check(p.desired(33401)==0);
        }
        TurnCameraPolicy p=new TurnCameraPolicy();p.configure(11,24);check(p.left==0&&p.right==0);
        p.configure(5,6);p.update(left,100);p.update(forward,200);p.update(left,650);check(p.desired(650)==5);
        p.update(forward,900);check(p.desired(2000)==5);check(p.desired(2100)==0);
        p.update(left,2200);p.suppress();p.update(forward,2300);p.update(left,2800);check(p.desired(2800)==0);
        p.clear();p.update(0,3000);check(p.desired(3000)==0);
        check(!TurnCameraPolicy.allowed(11));check(!TurnCameraPolicy.allowed(-1));
        System.out.println("TurnCameraPolicyTest: "+checks+" checks passed");
    }
}
