package dev.vehicledashboard;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;
public final class CanLogTest {
 static void waitFor(CanLog log)throws Exception{for(int n=0;n<500&&!log.done;n++)Thread.sleep(10);if(!log.done)throw new AssertionError("Writer did not finish");}
 public static void main(String[] args)throws Exception{
  File f=File.createTempFile("can-log-test",".jsonl");
  CanLog log=new CanLog(f);log.record(1019,new int[]{-29,54,0,255},new float[]{1.25f,Float.NaN},new String[]{"quote\"line\n",null});
  log.record(1199,null,null,null);log.event("marker","TPMS screen");log.stop("test complete");log.record(1,new int[]{99},null,null);waitFor(log);
  String data=new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);
  if(!data.contains("E3 36 00 FF")||!data.contains("[-29, 54, 0, 255]")||!data.contains("1.25,\"NaN\""))throw new AssertionError("Lossy payload");
  if(!data.contains("quote\\\"line\\u000a")||!data.contains("\"code\":1199")||!data.contains("\"ints\":null"))throw new AssertionError("Escaping/nulls/range");
  if(log.received.get()!=2||log.payloads.get()!=1||log.dropped.get()!=0||!data.contains("\"kind\":\"summary\""))throw new AssertionError("Stop/counts/summary");
  File cap=File.createTempFile("can-limit-test",".jsonl");CanLog limited=new CanLog(cap,1024);for(int n=0;n<200;n++)limited.record(1019,new int[]{54,n},null,null);limited.stop("test limit");waitFor(limited);
  if(limited.error.isEmpty()||limited.dropped.get()==0||cap.length()>1600)throw new AssertionError("Size cap");
  Files.delete(f.toPath());Files.delete(cap.toPath());System.out.println("Passed 4 CAN log groups: lossless payload, JSON escaping, stop/counts, bounded file");
 }
}
