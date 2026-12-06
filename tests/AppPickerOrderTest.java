package com.syu.launcher.dualpane;
import java.util.*;

public final class AppPickerOrderTest {
    static int checks;
    static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    static final class Item implements AppPickerOrder.Entry {
        final String id,label,pkg;final int pane;
        Item(String id,String label,String pkg,int pane){this.id=id;this.label=label;this.pkg=pkg;this.pane=pane;}
        public String id(){return id;}public String label(){return label;}public String packageName(){return pkg;}public boolean suggested(int target){return pane==target;}
    }
    static String ordered(List<AppPickerOrder.Group<Item>> groups){StringJoiner s=new StringJoiner(",");for(AppPickerOrder.Group<Item> g:groups)for(Item item:g.apps)s.add(item.id);return s.toString();}
    public static void main(String[] args){
        Item maps=new Item("maps","Maps","com.google.android.apps.maps",1),waze=new Item("waze","Waze","com.waze",1),music=new Item("music","YouTube","com.google.android.youtube",0),browser=new Item("browser","Browser","vendor.browser",-2),clock=new Item("clock","Alarm","vendor.clock",-2);
        List<Item> all=Arrays.asList(waze,music,maps,browser,clock,maps);
        Set<String> pins=new HashSet<>();
        List<AppPickerOrder.Group<Item>> nav=AppPickerOrder.groups(all,1,pins,"");
        check(nav.size()==2&&nav.get(0).title.equals("Navigation apps"));check(ordered(nav).equals("maps,waze,clock,browser,music"));
        List<AppPickerOrder.Group<Item>> audio=AppPickerOrder.groups(all,0,pins,"");check(audio.get(0).title.equals("Music apps"));check(ordered(audio).equals("music,clock,browser,maps,waze"));
        pins.add("browser");pins.add("waze");pins.add("uninstalled");
        nav=AppPickerOrder.groups(all,1,pins,"");check(nav.size()==3&&nav.get(0).title.equals("Pinned"));check(ordered(nav).equals("browser,waze,maps,clock,music"));check(nav.get(1).apps.size()==1);
        check(ordered(AppPickerOrder.groups(all,1,pins,"   MAPS  ")).equals("maps"));
        check(ordered(AppPickerOrder.groups(all,1,pins,"vendor")).equals("browser,clock"));
        check(AppPickerOrder.groups(all,1,pins,"nomatch").isEmpty());check(AppPickerOrder.groups(Collections.<Item>emptyList(),1,pins,"").isEmpty());
        check(ordered(AppPickerOrder.groups(all,1,pins,null)).equals("browser,waze,maps,clock,music"));
        pins.remove("waze");check(ordered(AppPickerOrder.groups(all,1,pins,"")).equals("browser,maps,waze,clock,music"));
        check(AppPickerOrder.groups(all,-1,Collections.emptySet(),"").size()==1);check(ordered(AppPickerOrder.groups(all,-1,Collections.emptySet(),"")).equals("clock,browser,maps,waze,music"));
        check(!AppPickerOrder.pinKey(0).equals(AppPickerOrder.pinKey(1)));check(!AppPickerOrder.pinKey(-1).equals(AppPickerOrder.pinKey(0)));
        check(AppPickerOrder.knownNavigation("com.waze"));check(AppPickerOrder.knownNavigation("com.nng.igo.primong.igoworld"));check(!AppPickerOrder.knownNavigation("vendor.random"));
        check(AppPickerOrder.knownMusic("com.spotify.music"));check(AppPickerOrder.knownMusic("com.google.android.youtube"));check(!AppPickerOrder.knownMusic("com.google.android.apps.maps"));
        System.out.println("AppPickerOrderTest: "+checks+" checks passed");
    }
}
