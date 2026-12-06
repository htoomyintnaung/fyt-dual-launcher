package dev.vehicledashboard;
import android.content.*;import android.database.Cursor;import android.net.Uri;import android.os.*;import android.provider.MediaStore;
import java.io.*;

/** Publishes only this app's capture files; no broad storage access on Android 10+. */
final class CaptureStorage {
    static final String PATH="/sdcard/Download/VehicleStudio/";
    private static void copy(File file,OutputStream out)throws IOException{if(out==null)throw new IOException("Storage returned no output stream");try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}}
    static synchronized String save(Context context,File source)throws IOException{
        if(Build.VERSION.SDK_INT<29){
            File dir=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"VehicleStudio");
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create "+dir);
            File target=new File(dir,source.getName());if(target.isFile()&&target.length()==source.length())return PATH+target.getName();
            if(target.exists())target=new File(dir,System.currentTimeMillis()+"-"+source.getName());
            File partial=File.createTempFile("capture-",".partial",dir);
            try{try(OutputStream out=new FileOutputStream(partial)){copy(source,out);}java.nio.file.Files.move(partial.toPath(),target.toPath());}finally{if(partial.exists())partial.delete();}
            return PATH+target.getName();
        }
        ContentResolver resolver=context.getContentResolver();SharedPreferences prefs=context.getSharedPreferences("can-export",0);
        String previous=prefs.getString(source.getName(),null);
        if(previous!=null)try(Cursor c=resolver.query(Uri.parse(previous),new String[]{MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.SIZE},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getLong(1)==source.length())return PATH+c.getString(0);
        }catch(Exception ignored){}
        ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,source.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/VehicleStudio/");v.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=null;
        try{uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Downloads storage unavailable");
            try(OutputStream out=resolver.openOutputStream(uri,"w")){copy(source,out);}
            v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(resolver.update(uri,v,null,null)!=1)throw new IOException("Cannot publish capture");
            prefs.edit().putString(source.getName(),uri.toString()).apply();
            try(Cursor c=resolver.query(uri,new String[]{MediaStore.MediaColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return PATH+c.getString(0);}
            return PATH+source.getName();
        }catch(Exception e){if(uri!=null)try{resolver.delete(uri,null,null);}catch(Exception ignored){}throw new IOException("Save to Downloads failed: "+e.getMessage(),e);}
    }
}
