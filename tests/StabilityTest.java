package com.syu.launcher.dualpane;
import java.io.*;
import java.nio.file.Files;
public final class StabilityTest {
    public static void main(String[] args)throws Exception{
        WorkGate gate=new WorkGate();if(!gate.begin())throw new AssertionError("First batch rejected");
        for(int i=0;i<100000;i++)if(gate.begin())throw new AssertionError("Unbounded capture queue");
        if(!gate.complete()||!gate.begin()||gate.complete())throw new AssertionError("Dirty-bit drain");
        File dir=Files.createTempDirectory("dualpane-stability").toFile(),journal=new File(dir,"crash.txt");
        try{
            if(!CrashJournal.read(journal).contains("No Java exception"))throw new AssertionError("Missing journal");
            CrashJournal.save(journal,"fixture",Thread.currentThread(),new IllegalStateException("synthetic failure"));
            String report=CrashJournal.read(journal);if(!report.contains("synthetic failure")||!report.contains("StabilityTest.main"))throw new AssertionError("Missing stack");
            char[] huge=new char[CrashJournal.LIMIT*3];java.util.Arrays.fill(huge,'x');
            CrashJournal.save(journal,"fixture",Thread.currentThread(),new RuntimeException(new String(huge)));
            if(CrashJournal.read(journal).length()!=CrashJournal.LIMIT||journal.length()>CrashJournal.LIMIT*4L||new File(journal.getPath()+".part").exists())throw new AssertionError("Journal bounds/atomic replacement");
        }finally{journal.delete();dir.delete();}
        System.out.println("StabilityTest: 100006 queue/journal checks passed");
    }
}
