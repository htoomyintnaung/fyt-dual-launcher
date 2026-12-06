package dev.vehicledashboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded asynchronous JSONL recorder. Never silently wraps/overwrites a session. */
final class CanLog {
    static final long LIMIT=50L*1024*1024;
    final File file;final long origin=System.nanoTime();
    final ArrayBlockingQueue<String> queue=new ArrayBlockingQueue<>(8192);
    final AtomicLong received=new AtomicLong(),dropped=new AtomicLong(),payloads=new AtomicLong();
    volatile long bytes;volatile boolean closing,done;volatile String error="";
    private final OutputStream output;private final long limit;private final Runnable finished;
    CanLog(File file)throws IOException{this(file,LIMIT);}
    CanLog(File file,long limit)throws IOException{this(file,limit,null);}
    CanLog(File file,long limit,Runnable finished)throws IOException{
        this.file=file;this.limit=limit;this.finished=finished;output=new BufferedOutputStream(new FileOutputStream(file));
        event("start", "MyPorsche 0.38; module 7 only; callback codes 0..1199. Adapter/MCU payloads are not guaranteed physical CAN frames. No TX capture. Initial profile/forwarding callbacks may be cached or acknowledgments.");
        Thread t=new Thread(this::write,"can-log-writer");t.start();
    }
    static String quote(String s){if(s==null)return "null";StringBuilder b=new StringBuilder("\"");for(char c:s.toCharArray()){
        if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<32)b.append(String.format(java.util.Locale.US,"\\u%04x",(int)c));else b.append(c);
    }return b.append('"').toString();}
    static String ints(int[] a){if(a==null)return "null";return java.util.Arrays.toString(a);}
    static String floats(float[] a){if(a==null)return "null";StringBuilder b=new StringBuilder("[");for(int i=0;i<a.length;i++){if(i>0)b.append(',');b.append(Float.isNaN(a[i])||Float.isInfinite(a[i])?quote(String.valueOf(a[i])):String.valueOf(a[i]));}return b.append(']').toString();}
    static String strings(String[] a){if(a==null)return "null";StringBuilder b=new StringBuilder("[");for(int i=0;i<a.length;i++){if(i>0)b.append(',');b.append(quote(a[i]));}return b.append(']').toString();}
    static String hex(int[] a){if(a==null)return null;StringBuilder b=new StringBuilder();for(int v:a){if(b.length()>0)b.append(' ');b.append(String.format(java.util.Locale.US,"%02X",v&255));}return b.toString();}
    private String time(){return "\"wall_time_ms\":"+System.currentTimeMillis()+",\"elapsed_ns\":"+(System.nanoTime()-origin);}
    synchronized void event(String kind,String text){if(!closing&&!done)offer("{"+time()+",\"kind\":"+quote(kind)+",\"message\":"+quote(text)+"}");}
    synchronized void record(int code,int[] i,float[] f,String[] s){if(closing||done)return;
        received.incrementAndGet();boolean raw=code==1019||code==1024;if(raw&&i!=null&&i.length>1)payloads.incrementAndGet();
        offer("{"+time()+",\"module\":7,\"code\":"+code+",\"kind\":"+quote(raw?"adapter_callback":"decoded_callback")+",\"ints\":"+ints(i)+",\"floats\":"+floats(f)+",\"strings\":"+strings(s)+(raw?",\"hex\":"+quote(hex(i)):"")+"}");
    }
    private void offer(String line){if(!queue.offer(line))dropped.incrementAndGet();}
    synchronized void stop(String reason){if(!closing){event("stop",reason);closing=true;}}
    private void write(){long flushed=System.nanoTime();try{
        while(!closing||!queue.isEmpty()){
            String line=queue.poll(200,TimeUnit.MILLISECONDS);
            if(line!=null){byte[] data=(line+"\n").getBytes(StandardCharsets.UTF_8);
                if(bytes+data.length>limit){synchronized(this){error="Session size limit reached; capture stopped";closing=true;dropped.incrementAndGet();dropped.addAndGet(queue.size());queue.clear();}break;}
                output.write(data);bytes+=data.length;
            }
            if(System.nanoTime()-flushed>1000000000L){output.flush();flushed=System.nanoTime();}
        }
        String end="{\"kind\":\"summary\",\"callbacks_received\":"+received.get()+",\"adapter_payload_callbacks\":"+payloads.get()+",\"dropped_records\":"+dropped.get()+",\"error\":"+quote(error)+"}\n";
        output.write(end.getBytes(StandardCharsets.UTF_8));output.flush();
    }catch(Exception e){error="Logging failed: "+e.getClass().getSimpleName()+" "+e.getMessage();}
    finally{closing=true;try{output.close();}catch(IOException e){if(error.isEmpty())error="Close failed: "+e.getMessage();}done=true;if(finished!=null)finished.run();}}
}
