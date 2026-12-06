package com.syu.launcher.dualpane;

public final class PaneLayoutTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        PaneLayout state=new PaneLayout(50);check(state.shown(0)&&state.shown(1));check(state.selected(0)&&!state.selected(1));
        check(state.musicWidth(1752,639,360)==1136);
        check(state.musicWidth(1000,720,360)==640);
        check(state.musicWidth(100,720,360)==50);
        check(state.musicWidth(0,0,360)==0);
        state.focus(0);check(state.split==65&&state.expanded==-1&&state.selected(0)&&!state.selected(1));
        state.full(1);check(!state.shown(0)&&state.shown(1)&&state.selected(1));check(state.split==65);
        state.focus(1);check(state.split==35&&state.expanded==-1&&state.shown(0));
        check(!state.musicVideo&&state.musicWidth(1000,600,240)==350);
        state.full(0);check(state.shown(0)&&!state.shown(1)&&state.selected(0));
        state.full(0);check(state.expanded==0);state.restore();check(state.expanded==-1&&state.split==35);
        state.full(1);state.equal();check(state.split==50&&state.shown(0)&&state.shown(1));
        check(!state.musicVideo&&state.musicWidth(1000,600,240)==500);
        state.focus(0);check(state.musicVideo&&state.musicWidth(1600,720,240)==1280);
        for(int h=100;h<=1080;h++)check(Math.abs(state.musicWidth(3000,h,240)-h*16d/9d)<=.5);
        check(new PaneLayout(-100).split==35);check(new PaneLayout(200).split==65);
        for(int i=0;i<100;i++){state.focus(i%2);state.full(1-i%2);state.restore();check(state.shown(0)&&state.shown(1));}
        try{state.focus(2);throw new AssertionError("invalid pane accepted");}catch(IllegalArgumentException expected){checks++;}
        System.out.println("PaneLayoutTest: "+checks+" checks passed");
    }
}
