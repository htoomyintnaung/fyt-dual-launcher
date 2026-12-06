package com.syu.launcher.dualpane;

import java.net.URI;

/** Pure, testable limits. The release feed is data, never a command source. */
final class UpdatePolicy {
    static final String HOST="dualdash.technomation.asia";
    static final String PACKAGE="com.syu.launcher.dualpane";
    static final String FEED="https://"+HOST+"/updates/stable.json";
    static final long MAX_APK=100L*1024*1024;
    static void validate(String pkg,long code,String name,String url,String sha,long size,int minSdk,long installed,int sdk){
        if(!PACKAGE.equals(pkg))throw new IllegalArgumentException("Wrong package in release feed");
        if(code<=installed||code>2100000000L)throw new IllegalArgumentException("Release is not newer");
        if(name==null||!name.matches("[0-9]+\\.[0-9]+"))throw new IllegalArgumentException("Invalid version name");
        if(sha==null||!sha.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid SHA-256");
        if(size<1024||size>MAX_APK)throw new IllegalArgumentException("APK size outside limits");
        if(minSdk<33||minSdk>sdk)throw new IllegalArgumentException("Update requires a different Android version");
        URI uri=URI.create(url);
        if(!"https".equals(uri.getScheme())||!HOST.equals(uri.getHost())||uri.getPort()!=-1||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||
           !uri.getRawPath().equals("/releases/DualPane-"+name+".apk"))throw new IllegalArgumentException("Untrusted release URL");
    }
}
