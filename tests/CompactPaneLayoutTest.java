package com.syu.launcher.dualpane;
public final class CompactPaneLayoutTest {
    public static void main(String[] args){
        int checks=0;
        for(int total=-20;total<=8192;total++)for(int gap:new int[]{-1,0,6,9,180}){
            CompactPaneLayout p=CompactPaneLayout.calculate(total,gap);
            int available=Math.max(0,total),spacing=Math.min(available,Math.max(0,gap));
            if(p.music<0||p.map<0||p.dashboard<0)throw new AssertionError("Negative width");
            if(p.music+p.map+p.dashboard+spacing!=available)throw new AssertionError("Lost space");
            int max=Math.max(p.music,Math.max(p.map,p.dashboard)),min=Math.min(p.music,Math.min(p.map,p.dashboard));
            if(max-min>1)throw new AssertionError("Columns not equal");
            CompactPaneLayout again=CompactPaneLayout.calculate(total,gap);
            if(again.music!=p.music||again.map!=p.map||again.dashboard!=p.dashboard)throw new AssertionError("Unstable resize");
            checks++;
        }
        System.out.println("CompactPaneLayoutTest: "+checks+" checks passed");
    }
}
