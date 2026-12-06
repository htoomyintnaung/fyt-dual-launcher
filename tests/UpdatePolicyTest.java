package com.syu.launcher.dualpane;
public final class UpdatePolicyTest {
    static int count;
    static void check(String pkg,long code,String name,String url,String sha,long size,int minSdk,boolean ok){
        boolean accepted=true;try{UpdatePolicy.validate(pkg,code,name,url,sha,size,minSdk,38,33);}catch(RuntimeException e){accepted=false;}
        if(accepted!=ok)throw new AssertionError("Policy mismatch: "+url+" code="+code);count++;
    }
    public static void main(String[] args){
        String p=UpdatePolicy.PACKAGE,u="https://dualdash.technomation.asia/releases/DualPane-0.39.apk",s=new String(new char[64]).replace('\0','a');
        check(p,39,"0.39",u,s,2000,33,true);
        for(String bad:new String[]{u.replace("https:","http:"),u.replace("dualdash.","evil."),u+"?x=1",u+"#x",u.replace("/releases/","/releases/../"),u.replace("https://","https://user@"),u.replace(".asia/",".asia:443/"),u.replace("0.39","0.40")})check(p,39,"0.39",bad,s,2000,33,false);
        check("other",39,"0.39",u,s,2000,33,false);check(p,38,"0.39",u,s,2000,33,false);check(p,37,"0.39",u,s,2000,33,false);
        check(p,39,"0.39",u,"abc",2000,33,false);check(p,39,"0.39",u,s,101L*1024*1024,33,false);
        check(p,39,"0.39",u,s,100,33,false);check(p,39,"0.39",u,s,2000,34,false);
        System.out.println("UpdatePolicyTest PASS "+count+" cases");
    }
}
