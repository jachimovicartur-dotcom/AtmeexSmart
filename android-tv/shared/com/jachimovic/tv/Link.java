package com.jachimovic.tv;
import java.io.*;import java.net.*;import java.security.*;import java.util.*;import javax.crypto.*;import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;
final class Link implements Closeable {
 static final int PORT=47321, MAX=1500000; static final SecureRandom RNG=new SecureRandom();
 final Socket socket; final DataInputStream in; final DataOutputStream out; final byte[] tx,rx; long send=0,recv=0;
 static byte[] random(int n){byte[] b=new byte[n];RNG.nextBytes(b);return b;}
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.US,"%02X",v&255));return s.toString();}
 static String clean(String s){return s.replaceAll("[\\s-]","").toUpperCase(Locale.US);}
 static byte[] key(String s) throws Exception{ s=clean(s);if(!s.matches("[0-9A-F]{20}"))throw new IOException("Введи 20 знаков кода с ТВ"); byte[] b=new byte[10];for(int i=0;i<10;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;}
 static InetAddress privateIp(String s)throws Exception{if(!s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IOException("Введите локальный IPv4 адрес");InetAddress a=InetAddress.getByName(s);if(!(a instanceof Inet4Address)||!a.isSiteLocalAddress())throw new IOException("Только адрес домашней сети");return a;}
 static byte[] mac(byte[] secret,String label,byte[] a,byte[] b)throws Exception{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(secret,"HmacSHA256"));m.update(label.getBytes(StandardCharsets.US_ASCII));m.update(a);return m.doFinal(b);}
 static byte[] bytes(DataInputStream in,int n)throws IOException{byte[] b=new byte[n];in.readFully(b);return b;}
 static Link connect(String ip,String code)throws Exception{Socket s=new Socket();try{s.connect(new InetSocketAddress(privateIp(ip),PORT),3500);s.setSoTimeout(10000);s.setTcpNoDelay(true);DataInputStream i=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream o=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));byte[] secret=key(code),a=bytes(i,32),b=random(32);o.write(b);o.write(mac(secret,"JTV1-client-proof",a,b));o.flush();Link l=new Link(s,i,o,mac(secret,"JTV1-c2s",a,b),mac(secret,"JTV1-s2c",a,b));if(!l.readText().equals("JTV1-OK"))throw new IOException("Неверное сопряжение");return l;}catch(Exception e){s.close();throw e;}}
 static Link accept(Socket s,byte[] secret)throws Exception{s.setSoTimeout(10000);s.setTcpNoDelay(true);DataInputStream i=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream o=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));byte[] a=random(32);o.write(a);o.flush();byte[] b=bytes(i,32),proof=bytes(i,32);if(!MessageDigest.isEqual(proof,mac(secret,"JTV1-client-proof",a,b)))throw new IOException("Bad proof");Link l=new Link(s,i,o,mac(secret,"JTV1-s2c",a,b),mac(secret,"JTV1-c2s",a,b));l.writeText("JTV1-OK");return l;}
 Link(Socket s,DataInputStream i,DataOutputStream o,byte[] tx,byte[] rx){socket=s;in=i;out=o;this.tx=tx;this.rx=rx;}
 static byte[] crypt(int mode,byte[] key,long seq,byte[] data)throws Exception{byte[] iv=new byte[12];for(int i=0;i<8;i++)iv[11-i]=(byte)(seq>>>(8*i));Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));return c.doFinal(data);}
 synchronized void write(byte[] b)throws Exception{if(b.length>MAX)throw new IOException("Размер превышен");byte[] e=crypt(Cipher.ENCRYPT_MODE,tx,send++,b);out.writeInt(e.length);out.write(e);out.flush();}
 byte[] read()throws Exception{int n=in.readInt();if(n<16||n>MAX+16)throw new IOException("Размер сообщения");return crypt(Cipher.DECRYPT_MODE,rx,recv++,bytes(in,n));}
 void writeText(String t)throws Exception{write(t.getBytes(StandardCharsets.UTF_8));}
 String readText()throws Exception{byte[] b=read();if(b.length>2048)throw new IOException("Длинная команда");return new String(b,StandardCharsets.UTF_8);}
 public void close()throws IOException{socket.close();}
}
