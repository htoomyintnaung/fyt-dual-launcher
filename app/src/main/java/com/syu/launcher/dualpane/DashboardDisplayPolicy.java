package com.syu.launcher.dualpane;

/** Android display types: INTERNAL=1, EXTERNAL=2, WIFI=3, OVERLAY=4, VIRTUAL=5. */
final class DashboardDisplayPolicy {
    static boolean eligible(int id,int launcherId,int type,boolean valid,int state,int flags){
        return valid&&id>0&&id!=launcherId&&(type==1||type==2)&&state==2&&(flags&4)==0;
    }
    static int rank(int id){return id==2?0:id;}
}
