package com.syu.launcher.dualpane;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Bounded last Java failure; never substitutes for Android's crash handler. */
final class CrashJournal {
    static final int LIMIT=65536;
    static void save(File target,String header,Thread thread,Throwable error)throws IOException{
        final StringBuilder text=new StringBuilder();
        Writer bounded=new Writer(){
            public void write(char[] chars,int off,int len){int n=Math.min(len,LIMIT-text.length());if(n>0)text.append(chars,off,n);}
            public void flush(){}public void close(){}
        };
        PrintWriter out=new PrintWriter(bounded);out.println(header);out.println("UTC epoch ms: "+System.currentTimeMillis());
        out.println("Thread: "+thread.getName());error.printStackTrace(out);out.flush();
        File partial=new File(target.getPath()+".part");
        try{try(FileOutputStream stream=new FileOutputStream(partial)){stream.write(text.toString().getBytes(StandardCharsets.UTF_8));stream.getFD().sync();}
            Files.move(partial.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{partial.delete();}
    }
    static String read(File file)throws IOException{
        if(!file.isFile())return "No Java exception recorded by this build.";
        StringBuilder text=new StringBuilder();try(Reader reader=new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)){
            char[] buffer=new char[2048];int n;while(text.length()<LIMIT&&(n=reader.read(buffer,0,Math.min(buffer.length,LIMIT-text.length())))!=-1)text.append(buffer,0,n);
        }return text.toString();
    }
}
