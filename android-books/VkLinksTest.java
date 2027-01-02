package com.jachimovic.books;
public class VkLinksTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
   check(VkLinks.find("Книга https://vk.com/music/album/123.").equals("https://vk.com/music/album/123"));
   check(VkLinks.find("https://music.vk.com/album/abc").equals("https://music.vk.com/album/abc"));
   check(VkLinks.find("https://vk.cc/example").equals("https://vk.cc/example"));
   for(String bad:new String[]{"https://vk.com.evil.test/x","https://evil.test/?https%3A%2F%2Fvk.com","https://vk.com@evil.test/x","http://vk.com/music","javascript:alert(1)","https://vk.com:444/x","https://evil.test@vk.com/x"})check(VkLinks.find(bad).isEmpty());
   System.out.println("VK link validation tests passed");
 }
}
