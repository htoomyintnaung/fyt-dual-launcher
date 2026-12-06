package com.syu.launcher.dualpane;
public final class PaneDpiTest {
    public static void main(String[] args){
        if(PaneDpi.key(0).equals(PaneDpi.key(1)))throw new AssertionError("Shared key");
        for(int invalid:new int[]{0,-1,71,1001,Integer.MAX_VALUE})
            if(PaneDpi.effective(invalid,240)!=240)throw new AssertionError("Default fallback");
        for(int valid:new int[]{72,160,200,240,320,1000})
            if(PaneDpi.effective(valid,240)!=valid||PaneDpi.parse(" "+valid+" ")!=valid)throw new AssertionError("Valid DPI");
        for(String invalid:new String[]{"","0","71","1001","240.5","text","9999999999999"}){
            try{PaneDpi.parse(invalid);throw new AssertionError("Accepted "+invalid);}catch(IllegalArgumentException expected){}
        }
        try{PaneDpi.key(2);throw new AssertionError("Unknown pane");}catch(IllegalArgumentException expected){}
        System.out.println("PaneDpiTest PASS: independent keys, defaults, boundaries, invalid input");
    }
}
