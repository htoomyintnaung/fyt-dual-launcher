package com.syu.launcher.dualpane;

import android.Manifest;
import android.app.NotificationManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Foreground-only location, bounded weather requests, read-only media metadata. */
final class StatusBarData {
    interface Listener {void changed(String weather,String location,String title,String artist,int weatherCode);}
    private final Context context;private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LocationManager locations;private final MediaSessionManager media;
    private final SharedPreferences prefs;
    private ExecutorService worker;private boolean running,visible,locating,busy;private int generation;
    private long lastRequest,lastWeather;private Location lastPosition;
    private int weatherCode=-1;
    private String weather="Weather —",place="Enable location",title="Currently playing",artist="Tap to enable media access";
    private final LocationListener locationListener=this::location;
    private final Runnable tick=new Runnable(){public void run(){if(!running)return;if(visible){media();locationAccess();if(lastWeather>0&&SystemClock.elapsedRealtime()-lastWeather>60*60*1000L){weather="Weather —";emit();}}main.postDelayed(this,3000);}};
    StatusBarData(Context c,Listener l){context=c;listener=l;locations=c.getSystemService(LocationManager.class);media=c.getSystemService(MediaSessionManager.class);prefs=c.getSharedPreferences("status_bar",0);}
    void start(){if(running)return;running=true;worker=Executors.newSingleThreadExecutor();main.post(tick);}
    void visible(boolean value){visible=value;if(!value)stopLocation();else if(running){media();locationAccess();}}
    void stop(){running=false;generation++;main.removeCallbacksAndMessages(null);stopLocation();if(worker!=null)worker.shutdownNow();worker=null;busy=false;}
    void enableWeather(boolean enabled){prefs.edit().putBoolean("weather",enabled).apply();generation++;busy=false;lastRequest=0;lastWeather=0;lastPosition=null;weather="Weather —";place=enabled?"Waiting for location":"Enable location";stopLocation();if(enabled&&visible&&running)locationAccess();emit();}
    private void emit(){if("Weather —".equals(weather))weatherCode=-1;listener.changed(weather,place,title,artist,weatherCode);}
    private void media(){
        try{
            ComponentName access=new ComponentName(context,MediaAccessService.class);
            NotificationManager nm=context.getSystemService(NotificationManager.class);
            if(nm==null||!nm.isNotificationListenerAccessGranted(access)){title="Currently playing";artist="Tap to enable media access";emit();return;}
            MediaController best=null;int score=-1;
            for(MediaController c:media.getActiveSessions(access)){
                PlaybackState s=c.getPlaybackState();MediaMetadata m=c.getMetadata();if(m==null)continue;
                int rank=s!=null&&s.getState()==PlaybackState.STATE_PLAYING?3:s!=null&&s.getState()==PlaybackState.STATE_BUFFERING?2:s!=null&&s.getState()==PlaybackState.STATE_PAUSED?1:0;
                if(rank>score){best=c;score=rank;}
            }
            if(best==null||score<=0){title="Nothing playing";artist="";}
            else{MediaMetadata m=best.getMetadata();String name=m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);if(name==null||name.trim().isEmpty())name=m.getString(MediaMetadata.METADATA_KEY_TITLE);title=name==null||name.isEmpty()?"Track title unavailable":name;
                String performer=m.getString(MediaMetadata.METADATA_KEY_ARTIST);artist=(score==1?"Paused · ":score==2?"Buffering · ":"")+(performer==null?best.getPackageName():performer);}
        }catch(Exception unavailable){title="Currently playing";artist="Media access unavailable";}
        emit();
    }
    private void stopLocation(){if(locating&&locations!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}locating=false;}
    private void locationAccess(){
        if(!prefs.getBoolean("weather",false)){place="Enable location";return;}
        if(context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){stopLocation();weather="Weather —";place="Location permission needed";emit();return;}
        if(locations==null||!locations.isLocationEnabled()){stopLocation();weather="Weather —";place="Location is off";emit();return;}
        if(!locating){
            if(lastPosition==null)place="Waiting for location";
            for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER})try{
                if(!locations.isProviderEnabled(provider))continue;
                locations.requestLocationUpdates(provider,60000,500,locationListener,Looper.getMainLooper());locating=true;
                Location last=locations.getLastKnownLocation(provider);if(last!=null)location(last);
            }catch(Exception ignored){}
            if(!locating)place="Location unavailable";emit();
        }else for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER})try{Location last=locations.getLastKnownLocation(provider);if(last!=null)location(last);}catch(Exception ignored){}
    }
    private void location(Location l){
        if(!running||!visible||!prefs.getBoolean("weather",false)||worker==null)return;
        long now=SystemClock.elapsedRealtime();if(l==null||now-l.getElapsedRealtimeNanos()/1000000L>15*60*1000L)return;
        if(busy||lastRequest>0&&now-lastRequest<5*60*1000L)return;
        if(lastPosition!=null&&lastWeather>0&&now-lastWeather<30*60*1000L&&lastPosition.distanceTo(l)<5000)return;
        lastRequest=now;lastPosition=new Location(l);busy=true;final int ticket=generation;
        // Round to ~1 km: weather does not need exact coordinates.
        final double lat=Math.round(l.getLatitude()*100)/100.0,lon=Math.round(l.getLongitude()*100)/100.0;
        place=String.format(Locale.ROOT,"%.2f°, %.2f°",lat,lon);emit();
        if(Geocoder.isPresent())try{new Geocoder(context,Locale.getDefault()).getFromLocation(lat,lon,1,new Geocoder.GeocodeListener(){public void onGeocode(List<Address> values){main.post(()->{if(running&&visible&&ticket==generation&&!values.isEmpty()){Address a=values.get(0);String city=a.getLocality();if(city==null)city=a.getSubAdminArea();if(city==null)city=a.getAdminArea();if(city!=null){place=city;emit();}}});}});}catch(Exception ignored){}
        worker.execute(()->{
            String result="Weather —";boolean ok=false;int resultCode=-1;
            try{
                JSONObject current=new JSONObject(fetch(String.format(Locale.ROOT,"https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code",lat,lon))).getJSONObject("current");
                if(current.isNull("temperature_2m")||current.isNull("weather_code"))throw new IOException("Missing weather");
                double temp=current.getDouble("temperature_2m");if(!Double.isFinite(temp))throw new IOException("Invalid temperature");
                resultCode=current.getInt("weather_code");result=Math.round(temp)+"°C · "+condition(resultCode);ok=true;
            }catch(Exception ignored){}
            final String value=result;final boolean success=ok;final int valueCode=resultCode;main.post(()->{if(!running||ticket!=generation)return;busy=false;if(!visible)return;weather=value;weatherCode=valueCode;if(success)lastWeather=SystemClock.elapsedRealtime();emit();});
        });
    }
    static String condition(int code){if(code==0)return "Clear";if(code<=3&&code>=1)return "Cloudy";if(code==45||code==48)return "Fog";if(code>=51&&code<=67)return "Rain";if(code>=71&&code<=77||code==85||code==86)return "Snow";if(code>=80&&code<=82)return "Showers";if(code>=95&&code<=99)return "Storm";return "—";}
    private static String fetch(String address)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);
        try{if(c.getResponseCode()!=200)throw new IOException("Weather unavailable");try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[2048];int n;long end=SystemClock.elapsedRealtime()+15000;while((n=in.read(b))!=-1){if(out.size()+n>65536||SystemClock.elapsedRealtime()>end)throw new IOException("Weather response limit");out.write(b,0,n);}return out.toString("UTF-8");}}finally{c.disconnect();}
    }
}
