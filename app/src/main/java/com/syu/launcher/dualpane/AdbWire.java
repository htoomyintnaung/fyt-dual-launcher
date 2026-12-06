package com.syu.launcher.dualpane;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import javax.crypto.Cipher;

/** Small, bounded classic ADB transport. Only loopback; no discovery or remote hosts. */
final class AdbWire implements Closeable {
    static final int CNXN=word("CNXN"),AUTH=word("AUTH"),OPEN=word("OPEN"),OKAY=word("OKAY"),WRTE=word("WRTE"),CLSE=word("CLSE"),STLS=word("STLS");
    private final Socket socket=new Socket();
    private InputStream in; private OutputStream out;
    private volatile boolean closed;
    interface Output { void line(String value); }
    static int word(String s){byte[] b=s.getBytes(StandardCharsets.US_ASCII);return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt();}
    static final class Packet {final int command,a,b;final byte[] data;Packet(int c,int a,int b,byte[] d){command=c;this.a=a;this.b=b;data=d;}}
    static int checksum(byte[] data){int sum=0;for(byte b:data)sum+=b&255;return sum;}
    static byte[] encode(int c,int a,int b,byte[] data){return ByteBuffer.allocate(24+data.length).order(ByteOrder.LITTLE_ENDIAN).putInt(c).putInt(a).putInt(b).putInt(data.length).putInt(checksum(data)).putInt(c^(-1)).put(data).array();}
    static Packet read(InputStream in)throws IOException{
        byte[] header=new byte[24];new DataInputStream(in).readFully(header);ByteBuffer h=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int c=h.getInt(),a=h.getInt(),b=h.getInt(),n=h.getInt(),sum=h.getInt(),magic=h.getInt();
        if(magic!=(c^(-1))||n<0||n>1024*1024)throw new IOException("Invalid ADB packet");
        byte[] data=new byte[n];new DataInputStream(in).readFully(data);
        if(sum!=checksum(data))throw new IOException("ADB checksum mismatch");
        return new Packet(c,a,b,data);
    }
    static byte[] publicKey(RSAPublicKey key){
        BigInteger n=key.getModulus(),r32=BigInteger.ONE.shiftLeft(32);
        if(n.bitLength()!=2048)throw new IllegalArgumentException("ADB requires RSA-2048");
        ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(n.modInverse(r32).negate().mod(r32).intValue());
        little(b,n,256);little(b,BigInteger.ONE.shiftLeft(4096).mod(n),256);b.putInt(key.getPublicExponent().intValue());
        return b.array();
    }
    private static void little(ByteBuffer out,BigInteger n,int count){for(int i=0;i<count;i++)out.put(n.shiftRight(i*8).byteValue());}
    static byte[] sign(PrivateKey key,byte[] token)throws GeneralSecurityException{
        if(token.length!=20)throw new GeneralSecurityException("Unexpected ADB token length");
        // Token is already a SHA-1 digest. PKCS#1 DigestInfo, not a second hash.
        byte[] prefix={0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14};
        byte[] payload=new byte[prefix.length+20];System.arraycopy(prefix,0,payload,0,prefix.length);System.arraycopy(token,0,payload,prefix.length,20);
        Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.ENCRYPT_MODE,key);return cipher.doFinal(payload);
    }
    void connect(int port,KeyPair key,Output progress)throws Exception{
        if(port<1||port>65535)throw new IllegalArgumentException("Port must be 1–65535");
        socket.connect(new InetSocketAddress("127.0.0.1",port),4000);socket.setSoTimeout(60000);socket.setTcpNoDelay(true);
        in=socket.getInputStream();out=socket.getOutputStream();send(CNXN,0x01000000,4096,"host::\0".getBytes(StandardCharsets.UTF_8));
        int attempts=0;
        while(!closed){
            Packet p=read(in);
            if(p.command==CNXN)return;
            if(p.command==STLS)throw new IOException("This is a wireless-debugging TLS port. Pairing is not implemented; use local classic TCP ADB.");
            if(p.command!=AUTH||p.a!=1)throw new IOException("Unexpected ADB handshake");
            if(attempts++==0)send(AUTH,2,0,sign(key.getPrivate(),p.data));
            else if(attempts==2){
                progress.line("Approve the Android ‘Allow USB debugging?’ prompt for DualPane.");
                String pub=Base64.getEncoder().encodeToString(publicKey((RSAPublicKey)key.getPublic()))+" dualpane@localhost\0";
                send(AUTH,3,0,pub.getBytes(StandardCharsets.UTF_8));
            }else throw new IOException("ADB authorization was not accepted");
        }
        throw new IOException("Connection cancelled");
    }
    void shell(String command,Output output)throws IOException{
        socket.setSoTimeout(0);send(OPEN,1,0,("shell:"+command+"\0").getBytes(StandardCharsets.UTF_8));
        int remote=0;
        while(!closed){
            Packet p=read(in);
            if(p.b!=1)throw new IOException("Unexpected ADB stream ID");
            if(p.command==OKAY){if(remote!=0&&remote!=p.a)throw new IOException("ADB stream changed");remote=p.a;}
            else if(p.command==WRTE){if(remote==0||p.a!=remote)throw new IOException("Invalid ADB stream");output.line(new String(p.data,StandardCharsets.UTF_8));send(OKAY,1,remote,new byte[0]);}
            else if(p.command==CLSE){send(CLSE,1,p.a,new byte[0]);return;}
            else throw new IOException("Unexpected ADB stream message");
        }
    }
    private synchronized void send(int c,int a,int b,byte[] data)throws IOException{out.write(encode(c,a,b,data));out.flush();}
    @Override public void close(){closed=true;try{socket.close();}catch(IOException ignored){}}
}
