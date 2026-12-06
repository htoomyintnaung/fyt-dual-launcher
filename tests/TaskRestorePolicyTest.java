package com.syu.launcher.dualpane;
public final class TaskRestorePolicyTest {
    static int checks;
    static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        check(TaskRestorePolicy.matches("music","music",0,0));
        check(!TaskRestorePolicy.matches("music","maps",0,0));
        check(!TaskRestorePolicy.matches("music",null,0,0));
        check(!TaskRestorePolicy.matches(null,null,0,0));
        check(!TaskRestorePolicy.matches("music","music",10,0));
        check(TaskRestorePolicy.independentRoot(10,10,0,new int[]{10}));
        check(TaskRestorePolicy.independentRoot(10,10,0,new int[]{}));
        check(TaskRestorePolicy.independentRoot(10,10,0,null));
        check(!TaskRestorePolicy.independentRoot(10,9,0,new int[]{10}));
        check(!TaskRestorePolicy.independentRoot(10,10,1,new int[]{10}));
        check(!TaskRestorePolicy.independentRoot(10,10,0,new int[]{10,11}));
        check(!TaskRestorePolicy.independentRoot(-1,-1,0,null));
        for(int display=1;display<100;display++)check(!TaskRestorePolicy.independentRoot(10,10,display,null));
        System.out.println("TaskRestorePolicyTest: "+checks+" checks passed");
    }
}
