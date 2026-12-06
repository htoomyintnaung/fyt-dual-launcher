package com.syu.launcher.dualpane;
import java.lang.reflect.*;

/** No hidden-API bypass. Unsupported/denied APIs fail visibly. */
final class Hidden {
    static Object field(Object target,String name)throws Exception{return target.getClass().getField(name).get(target);}
    static Object call(Object target,String name,Class<?>[] types,Object...args)throws Exception{
        return target.getClass().getMethod(name,types).invoke(target,args);
    }
    static String error(Throwable error){
        while(error.getCause()!=null&&error.getCause()!=error&&!(error.getCause() instanceof android.os.RemoteException))error=error.getCause();
        String message=String.valueOf(error.getMessage());
        while(message.startsWith("IllegalStateException: "))message=message.substring(23);
        return message;
    }
}
