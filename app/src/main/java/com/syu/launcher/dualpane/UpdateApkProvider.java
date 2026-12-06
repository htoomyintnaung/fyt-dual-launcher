package com.syu.launcher.dualpane;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** A read-only, URI-granted view of exactly one private update APK. */
public final class UpdateApkProvider extends ContentProvider {
    static final String MIME="application/vnd.android.package-archive";
    static final Uri URI=Uri.parse("content://com.syu.launcher.dualpane.update-apk/pending.apk");
    private File apk(Uri uri)throws FileNotFoundException{
        if(!URI.equals(uri))throw new FileNotFoundException("Unknown update URI");
        File file=new File(getContext().getFilesDir(),"updates/pending.apk");
        if(!file.isFile())throw new FileNotFoundException("No downloaded update");
        return file;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){if(!URI.equals(uri))throw new IllegalArgumentException("Unknown update URI");return MIME;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(apk(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        final File file;try{file=apk(uri);}catch(FileNotFoundException e){throw new IllegalArgumentException(e);}
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(columns,1);Object[] values=new Object[columns.length];
        for(int i=0;i<columns.length;i++){
            if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))values[i]="DualPane-update.apk";
            else if(OpenableColumns.SIZE.equals(columns[i]))values[i]=file.length();
        }
        cursor.addRow(values);return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("Read only");}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException("Read only");}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException("Read only");}
}
