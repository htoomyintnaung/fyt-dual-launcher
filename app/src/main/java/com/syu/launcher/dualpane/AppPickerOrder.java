package com.syu.launcher.dualpane;

import java.util.*;

/** Pure picker policy. Pins outrank category suggestions; each component appears once. */
final class AppPickerOrder {
    interface Entry {
        String id();
        String label();
        String packageName();
        boolean suggested(int pane);
    }
    static final class Group<T> {
        final String title;
        final List<T> apps;
        Group(String title,List<T> apps){this.title=title;this.apps=apps;}
    }
    private static final Set<String> NAVIGATION=new HashSet<>(Arrays.asList(
        "com.google.android.apps.maps","com.google.android.apps.mapslite","com.waze",
        "com.autonavi.amapauto","com.autonavi.minimap","com.baidu.BaiduMap","com.baidu.navi",
        "com.here.app.maps","com.here.wego","com.sygic.aura","com.sygic.truck",
        "net.osmand","net.osmand.plus","com.mapswithme.maps.pro","app.organicmaps",
        "com.tomtom.gplay.navapp","com.tomtom.gplay.navapp.nds","com.tomtom.speedcams.android.map",
        "com.mapfactor.navigator","com.navitel","com.tencent.map"));
    private static final Set<String> MUSIC=new HashSet<>(Arrays.asList(
        "com.spotify.music","com.google.android.apps.youtube.music","com.google.android.youtube",
        "com.apple.android.music","com.amazon.mp3","com.aspiro.tidal","deezer.android.app",
        "com.soundcloud.android","com.maxmpz.audioplayer","org.videolan.vlc",
        "com.pandora.android","tunein.player","tunein.player.pro","com.syu.music","com.syu.radio",
        "com.syu.musictype","com.tencent.qqmusic","com.netease.cloudmusic","com.kugou.android"));
    static boolean knownNavigation(String pkg){return NAVIGATION.contains(pkg)||pkg.startsWith("com.nng.igo.");}
    static boolean knownMusic(String pkg){return MUSIC.contains(pkg);}
    static String pinKey(int pane){return pane==0?"picker_pins_music":pane==1?"picker_pins_navigation":"picker_pins_all";}
    static <T extends Entry> List<Group<T>> groups(List<T> installed,int pane,Set<String> pins,String query){
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        List<T> pinned=new ArrayList<>(),suggested=new ArrayList<>(),other=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(T app:installed){
            if(!seen.add(app.id())||!(app.label()+" "+app.packageName()).toLowerCase(Locale.ROOT).contains(q))continue;
            if(pins.contains(app.id()))pinned.add(app);
            else if(pane>=0&&app.suggested(pane))suggested.add(app);
            else other.add(app);
        }
        Comparator<T> alphabetical=(a,b)->{int result=a.label().compareToIgnoreCase(b.label());return result!=0?result:a.id().compareTo(b.id());};
        List<Group<T>> result=new ArrayList<>();
        for(List<T> group:Arrays.asList(pinned,suggested,other))group.sort(alphabetical);
        if(!pinned.isEmpty())result.add(new Group<>("Pinned",pinned));
        if(!suggested.isEmpty())result.add(new Group<>(pane==0?"Music apps":"Navigation apps",suggested));
        if(!other.isEmpty())result.add(new Group<>("All apps",other));
        return result;
    }
}
