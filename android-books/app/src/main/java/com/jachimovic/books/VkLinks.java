package com.jachimovic.books;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
final class VkLinks {
 static String find(String input){
   if(input==null||input.length()>32768)return "";
   Matcher m=Pattern.compile("(?i)https://[^\\s<>\\\"']+").matcher(input);
   while(m.find()){
     String candidate=m.group().replaceFirst("[.,;!?）)\\]»]+$","");
     try{
       URI u=new URI(candidate);String host=u.getHost();if(host==null)continue;host=host.toLowerCase(Locale.ROOT);
       if("https".equalsIgnoreCase(u.getScheme())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&
          (host.equals("vk.com")||host.equals("m.vk.com")||host.equals("music.vk.com")||host.equals("vk.ru")||host.equals("m.vk.ru")||host.equals("music.vk.ru")||host.equals("vk.cc")))return u.toASCIIString();
     }catch(Exception ignored){}
   }
   return "";
 }
}
