package com.syu.launcher.dualpane;
import java.util.*;
public final class PaneRouterTest {
    static int checks;
    static void eq(int a,int b){checks++;if(a!=b)throw new AssertionError(a+" != "+b);}
    public static void main(String[]args){
        PaneRouter<String> r=new PaneRouter<>();
        r.baseline(5);r.begin(0,"music");r.begin(1,"maps");
        eq(r.claim(5,Arrays.asList("music")),-1);
        eq(r.claim(90,Arrays.asList("unknown")),-1);
        eq(r.claim(12,Arrays.asList("maps")),1);
        eq(r.claim(11,Arrays.asList("music")),0);
        eq(r.owner(12),1);eq(r.owner(11),0);
        eq(r.claim(13,Arrays.asList("music")),-1);
        r.begin(0,"replacement");eq(r.claim(14,Arrays.asList("replacement")),-1);
        r.vanished(11);eq(r.claim(14,Arrays.asList("replacement")),0);
        eq(r.claim(14,Collections.emptyList()),0);
        r.vanished(14);r.begin(0,"old");r.begin(0,"new");
        eq(r.claim(15,Arrays.asList("old")),-1);
        r.cancel(0);eq(r.claim(15,Arrays.asList("new")),-1);
        r.clear();eq(r.owner(12),-1);
        for(int i=-100;i<=200;i++)eq(PaneRouter.clampSplit(i),Math.max(35,Math.min(65,i)));
        // Arrival ordering and repeated callbacks never cross pane identity.
        for(int j=0;j<100;j++){
            r.clear();r.begin(0,"a");r.begin(1,"b");
            int first=j%2;eq(r.claim(100+first,Arrays.asList(first==0?"a":"b")),first);
            eq(r.claim(101-first,Arrays.asList(first==0?"b":"a")),1-first);
            eq(r.owner(100),0);eq(r.owner(101),1);
        }
        System.out.println(checks+" pane routing/layout checks passed");
    }
}
