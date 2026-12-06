package com.syu.launcher.dualpane;

/** Restore only the requested app's independent task on the primary display. */
final class TaskRestorePolicy {
    static boolean matches(String requested,String basePackage,int user,int ownerUser){
        return requested!=null&&requested.equals(basePackage)&&user==ownerUser;
    }
    static boolean independentRoot(int taskId,int rootId,int sourceDisplay,int[] children){
        if(taskId<0||taskId!=rootId||sourceDisplay!=0)return false;
        if(children!=null)for(int child:children)if(child!=taskId)return false;
        return true;
    }
}
