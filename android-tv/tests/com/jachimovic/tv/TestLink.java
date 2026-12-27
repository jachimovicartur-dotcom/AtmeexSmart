package com.jachimovic.tv;
import java.net.*;import java.util.concurrent.*;import java.io.*;
public class TestLink{
 public static void main(String[] a)throws Exception{
  String code=Link.hex(Link.random(10)); ServerSocket ss=new ServerSocket(Link.PORT);ExecutorService ex=Executors.newSingleThreadExecutor();
  Future<String> f=ex.submit(()->{try(Socket s=ss.accept();Link l=Link.accept(s,Link.key(code))){String cmd=l.readText();l.writeText("OK "+cmd);byte[] data=l.read();if(data.length!=131072)throw new IOException("size");l.write(data);return cmd;}});
  String ip=null;for(var ni:java.util.Collections.list(NetworkInterface.getNetworkInterfaces()))for(var ad:java.util.Collections.list(ni.getInetAddresses()))if(ad instanceof Inet4Address&&ad.isSiteLocalAddress())ip=ad.getHostAddress();
  if(ip==null)throw new IOException("no private IP");try(Link l=Link.connect(ip,code)){l.writeText("PING");if(!l.readText().equals("OK PING"))throw new IOException("bad response");byte[] p=Link.random(131072);l.write(p);if(!java.util.Arrays.equals(p,l.read()))throw new IOException("data changed");}
  if(!f.get(5,TimeUnit.SECONDS).equals("PING"))throw new IOException("bad command");
  Future<Boolean> reject=ex.submit(()->{try(Socket s=ss.accept();Link l=Link.accept(s,Link.key(code))){return false;}catch(Exception e){return true;}});
  try(Link x=Link.connect(ip,"00112233445566778899")){throw new IOException("bad key accepted");}catch(Exception e){}
  if(!reject.get(5,TimeUnit.SECONDS))throw new IOException("wrong code accepted");ss.close();ex.shutdownNow();System.out.println("Encrypted roundtrip and incorrect code rejected");
 }
}
