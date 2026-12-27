package com.jachimovic.tv;
import android.content.*;import android.net.*;import java.io.*;import java.net.*;import java.util.*;import java.nio.charset.StandardCharsets;
final class LocalInstaller implements Closeable {
 final InetAddress tv; final ServerSocket server; final String path; final byte[] apk; final long expires=android.os.SystemClock.elapsedRealtime()+5*60*1000;volatile boolean running=true; volatile Socket active;
 LocalInstaller(Context ctx,String tvIp)throws Exception{
 tv=Link.privateIp(tvIp);
 InetAddress local=null;ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
 for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c==null||!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;LinkProperties prop=cm.getLinkProperties(n);if(prop==null)continue;for(LinkAddress la:prop.getLinkAddresses()){InetAddress a=la.getAddress();if(a instanceof Inet4Address&&a.isSiteLocalAddress()){local=a;break;}}if(local!=null)break;}
 if(local==null)throw new IOException("Подключи телефон к домашнему Wi-Fi.");
 try(InputStream i=ctx.getAssets().open("receiver.apk");ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=i.read(buf))!=-1){b.write(buf,0,n);if(b.size()>5*1024*1024)throw new IOException("Некорректный файл");}apk=b.toByteArray();}
 path="/"+Link.hex(Link.random(3)).toLowerCase(Locale.US)+".apk";
 ServerSocket s=new ServerSocket();try{s.setReuseAddress(true);s.bind(new InetSocketAddress(local,8765));s.setSoTimeout(1000);}catch(Exception e){s.close();throw e;}server=s;
 }
 String url(){return "http://"+server.getInetAddress().getHostAddress()+":8765"+path;}
 void start(Runnable downloaded,Runnable ended){new Thread(()->{try{while(running&&android.os.SystemClock.elapsedRealtime()<expires){try(Socket s=server.accept()){active=s;if(!tv.equals(s.getInetAddress()))continue;s.setSoTimeout(3000);InputStream in=s.getInputStream();ByteArrayOutputStream hdr=new ByteArrayOutputStream();int b,last=0;while((b=in.read())!=-1&&hdr.size()<8192){hdr.write(b);last=(last<<8)|b;if(last==0x0d0a0d0a)break;}if(last!=0x0d0a0d0a)continue;String first=new String(hdr.toByteArray(),StandardCharsets.US_ASCII).split("\r\n",2)[0];String[] parts=first.split(" ");boolean head=parts.length==3&&parts[0].equals("HEAD");boolean ok=parts.length==3&&(head||parts[0].equals("GET"))&&parts[1].equals(path);OutputStream out=s.getOutputStream();if(!ok){out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));out.flush();continue;}
 String h="HTTP/1.1 200 OK\r\nContent-Type: application/vnd.android.package-archive\r\nContent-Disposition: attachment; filename=\"Jachimovic_TV_Receiver_1.1_TEST.apk\"\r\nContent-Length: "+apk.length+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n";out.write(h.getBytes(StandardCharsets.US_ASCII));if(!head)out.write(apk);out.flush();if(!head)downloaded.run();
 }catch(SocketTimeoutException ignored){}catch(IOException ignored){}finally{active=null;}}}finally{try{close();}catch(IOException ignored){}ended.run();}},"tv-install-http").start();}
 public void close()throws IOException{running=false;Socket a=active;if(a!=null)try{a.close();}catch(IOException ignored){}server.close();}
}

