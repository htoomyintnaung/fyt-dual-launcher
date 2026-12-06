package com.syu.launcher.dualpane;
import java.util.Arrays;
public final class CameraPaneBoundsTest {
    private static int checks;
    private static void eq(int[] actual,int... expected){checks++;if(!Arrays.equals(actual,expected))throw new AssertionError(Arrays.toString(actual));}
    private static void invalid(int x,int y,int w,int h,int sw,int sh){checks++;if(CameraPaneBounds.request(x,y,w,h,sw,sh)!=null)throw new AssertionError("invalid bounds accepted");}
    public static void main(String[] args){
        eq(CameraPaneBounds.request(9,45,870,603,1920,720),9,72,870,603);
        eq(CameraPaneBounds.request(6,30,600,430,1280,480),6,20,600,430);
        eq(CameraPaneBounds.request(0,0,1920,720,1920,720),0,0,1920,720);
        eq(CameraPaneBounds.request(9,9,1130,702,1920,720),9,9,1130,702);
        for(int y=0;y<100;y++)for(int h=1;h<=600;h+=50){
            int[] r=CameraPaneBounds.request(9,y,850,h,1920,720);
            eq(r,9,720-y-h,850,h);
            checks++;if(720-r[1]-r[3]!=y)throw new AssertionError("vendor conversion");
        }
        invalid(-1,0,1,1,1920,720);invalid(0,-1,1,1,1920,720);
        invalid(0,0,0,1,1920,720);invalid(0,0,1,0,1920,720);
        invalid(1910,0,20,1,1920,720);invalid(0,710,1,20,1920,720);
        invalid(Integer.MAX_VALUE,0,20,1,1920,720);invalid(0,0,1,1,0,720);
        eq(CameraPaneBounds.fitRequest(9,45,870,603,1920,720),12,131,864,486);
        eq(CameraPaneBounds.fitRequest(0,0,1920,720,1920,720),320,0,1280,720);
        for(int w=32;w<1800;w+=17)for(int h=18;h<660;h+=19){
            int[] r=CameraPaneBounds.fitRequest(9,30,w,h,1920,720);
            checks++;if(r==null||r[2]*9!=r[3]*16||r[2]%2!=0||r[3]%2!=0)throw new AssertionError("aspect/even dimensions");
            int top=720-r[1]-r[3];
            checks++;if(r[0]<9||top<30||r[0]+r[2]>9+w||top+r[3]>30+h)throw new AssertionError("outside pane");
            checks++;if(Math.abs((r[0]-9)*2+r[2]-w)>1||Math.abs((top-30)*2+r[3]-h)>1)throw new AssertionError("not centered");
        }
        eq(CameraPaneBounds.fitRequest(0,0,31,17,1920,720),(int[])null);
        eq(CameraPaneBounds.fitRequest(-1,0,800,600,1920,720),(int[])null);
        System.out.println("CameraPaneBoundsTest: "+checks+" checks passed");
    }
}
