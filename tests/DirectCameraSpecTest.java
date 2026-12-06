package com.syu.launcher.dualpane;
public final class DirectCameraSpecTest {
    private static int count;
    private static void check(boolean value){count++;if(!value)throw new AssertionError("Check "+count);}
    public static void main(String[] args){
        check(DirectCameraSpec.defaultId(5).equals("4"));
        check(DirectCameraSpec.defaultId(6).equals("3"));
        check(DirectCameraSpec.defaultId(1).equals("5"));
        check(DirectCameraSpec.defaultId(2).equals("6"));
        for(int i=0;i<64;i++)check(DirectCameraSpec.validId(""+i));
        for(String s:new String[]{null,"","-1","64","100"," 3","3 ","3;id","0/1","abc"})check(!DirectCameraSpec.validId(s));
        check(DirectCameraSpec.score(1280,720)<DirectCameraSpec.score(1920,1080));
        check(DirectCameraSpec.score(1280,720)<DirectCameraSpec.score(640,480));
        check(DirectCameraSpec.score(640,480)<DirectCameraSpec.score(4096,2160));
        check(DirectCameraSpec.score(0,0)==Long.MAX_VALUE);
        TurnCameraPolicy p=new TurnCameraPolicy();p.configure(5,6);
        p.update(4096,100);check(p.desired(100)==5);
        p.update(8192,200);check(p.desired(200)==6);
        p.update(8192|131072,300);check(p.desired(300)==0);
        p.update(4096|8192,400);check(p.desired(400)==0);
        p.update(4096,500);check(p.desired(500)==5);
        p.update(65536,600);check(p.desired(1799)==5);check(p.desired(1800)==0);
        p.update(8192,2000);p.suppress();check(p.desired(2001)==0);
        p.update(65536,2100);check(p.desired(3300)==0);
        p.update(8192,3400);check(p.desired(3400)==6);check(p.desired(33401)==0);
        p.clear();check(p.desired(35000)==0);
        System.out.println("Direct camera: "+count+" checks passed");
    }
}
