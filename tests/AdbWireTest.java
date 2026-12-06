package com.syu.launcher.dualpane;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.Cipher;

public final class AdbWireTest {
    static int checks;
    static void ok(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    public static void main(String[] args)throws Exception{
        KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);KeyPair key=generator.generateKeyPair();
        byte[] token=new byte[20];new SecureRandom().nextBytes(token);
        byte[] signed=AdbWire.sign(key.getPrivate(),token);ok(signed.length==256);
        Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.DECRYPT_MODE,key.getPublic());byte[] digestInfo=cipher.doFinal(signed);ok(digestInfo.length==35);ok(Arrays.equals(token,Arrays.copyOfRange(digestInfo,15,35)));
        byte[] publicKey=AdbWire.publicKey((RSAPublicKey)key.getPublic());ok(publicKey.length==524);
        ByteBuffer pub=ByteBuffer.wrap(publicKey).order(ByteOrder.LITTLE_ENDIAN);ok(pub.getInt()==64);int n0=pub.getInt();long low=pub.getInt()&0xffffffffL;ok(((low*(n0&0xffffffffL))&0xffffffffL)==0xffffffffL);ok(pub.getInt(520)==65537);
        for(int n:new int[]{0,1,20,4096}){byte[] data=new byte[n];new SecureRandom().nextBytes(data);AdbWire.Packet p=AdbWire.read(new ByteArrayInputStream(AdbWire.encode(AdbWire.WRTE,5,1,data)));ok(p.command==AdbWire.WRTE&&p.a==5&&p.b==1&&Arrays.equals(data,p.data));}
        byte[] bad=AdbWire.encode(AdbWire.AUTH,1,0,token);bad[20]^=1;reject(bad);bad=AdbWire.encode(AdbWire.AUTH,1,0,token);bad[24]^=1;reject(bad);bad=AdbWire.encode(AdbWire.AUTH,1,0,token);ByteBuffer.wrap(bad).order(ByteOrder.LITTLE_ENDIAN).putInt(12,2000000);reject(bad);reject(new byte[7]);
        try{AdbWire.sign(key.getPrivate(),new byte[19]);throw new AssertionError();}catch(GeneralSecurityException expected){checks++;}
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){
            ExecutorService executor=Executors.newSingleThreadExecutor();
            Future<?> mock=executor.submit(()->{try(Socket s=server.accept()){
                s.setSoTimeout(5000);InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
                ok(AdbWire.read(in).command==AdbWire.CNXN);
                out.write(AdbWire.encode(AdbWire.AUTH,1,0,token));AdbWire.Packet signature=AdbWire.read(in);ok(signature.command==AdbWire.AUTH&&signature.a==2&&signature.data.length==256);
                out.write(AdbWire.encode(AdbWire.AUTH,1,0,token));AdbWire.Packet publicPacket=AdbWire.read(in);ok(publicPacket.a==3&&publicPacket.data[publicPacket.data.length-1]==0);
                out.write(AdbWire.encode(AdbWire.CNXN,0x01000000,4096,new byte[0]));AdbWire.Packet open=AdbWire.read(in);ok(open.command==AdbWire.OPEN&&new String(open.data,StandardCharsets.UTF_8).equals("shell:id\0"));
                out.write(AdbWire.encode(AdbWire.OKAY,8,1,new byte[0]));out.write(AdbWire.encode(AdbWire.WRTE,8,1,"uid=2000".getBytes(StandardCharsets.UTF_8)));ok(AdbWire.read(in).command==AdbWire.OKAY);
                out.write(AdbWire.encode(AdbWire.CLSE,8,1,new byte[0]));ok(AdbWire.read(in).command==AdbWire.CLSE);
            }catch(Exception e){throw new RuntimeException(e);}});
            try(AdbWire adb=new AdbWire()){adb.connect(server.getLocalPort(),key,s->{});StringBuilder output=new StringBuilder();adb.shell("id",output::append);ok(output.toString().equals("uid=2000"));}mock.get(10,TimeUnit.SECONDS);executor.shutdownNow();
        }
        System.out.println(checks+" ADB protocol/crypto/transport checks passed");
    }
    static void reject(byte[] data)throws Exception{try{AdbWire.read(new ByteArrayInputStream(data));throw new AssertionError("invalid packet accepted");}catch(IOException expected){checks++;}}
}
