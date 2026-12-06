package com.syu.launcher.dualpane;
public final class DashboardDisplayPolicyTest {
    private static int checks;
    private static void check(boolean ok){checks++;if(!ok)throw new AssertionError("Check "+checks);}
    public static void main(String[] args){
        check(DashboardDisplayPolicy.eligible(2,0,1,true,2,0));
        check(DashboardDisplayPolicy.eligible(3,0,2,true,2,0));
        check(!DashboardDisplayPolicy.eligible(0,0,1,true,2,0));
        check(!DashboardDisplayPolicy.eligible(2,2,1,true,2,0));
        check(!DashboardDisplayPolicy.eligible(2,0,1,false,2,0));
        check(!DashboardDisplayPolicy.eligible(2,0,1,true,2,4));
        for(int type=0;type<8;type++)for(int state=0;state<7;state++)
            check(DashboardDisplayPolicy.eligible(2,0,type,true,state,0)==((type==1||type==2)&&state==2));
        for(int id=1;id<100;id++)check(!DashboardDisplayPolicy.eligible(id,0,5,true,2,0));
        check(DashboardDisplayPolicy.rank(2)<DashboardDisplayPolicy.rank(1));
        System.out.println("DashboardDisplayPolicyTest: "+checks+" checks passed");
    }
}
