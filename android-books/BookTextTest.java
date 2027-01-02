package com.jachimovic.books;
import java.io.*;import java.nio.charset.*;import java.util.*;import java.util.zip.*;
public class BookTextTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] a)throws Exception{
  String t="Привет! Это тест книги. ";
  check(BookText.decode(t.getBytes(StandardCharsets.UTF_8)).equals(t));check(BookText.decode(t.getBytes(Charset.forName("windows-1251"))).equals(t));
  List<String> x=BookText.split(t.repeat(100));check(x.size()>1);check(x.stream().allMatch(v->v.length()<=340));
  check(String.join(" ",x).replaceAll("\\s+"," ").equals(t.repeat(100).trim()));
  check(BookText.html("<p>Привет &amp; мир!</p><script>BAD</script>").equals("Привет & мир!"));
  String fb="<FictionBook xmlns='http://www.gribuser.ru/xml/fictionbook/2.0'><body><section><p>Один</p><p>Два</p></section></body></FictionBook>";
  check(BookText.text(new ByteArrayInputStream(fb.getBytes(StandardCharsets.UTF_8)),"a.fb2").equals("Один\nДва"));
  ByteArrayOutputStream buf=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(buf)){for(String[] pair:new String[][]{{"META-INF/container.xml","<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>"},{"OPS/book.opf","<package><manifest><item id='a' href='a.xhtml'/><item id='b' href='b.xhtml'/></manifest><spine><itemref idref='b'/><itemref idref='a'/></spine></package>"},{"OPS/a.xhtml","<p>Вторая</p>"},{"OPS/b.xhtml","<p>Первая</p>"}}){z.putNextEntry(new ZipEntry(pair[0]));z.write(pair[1].getBytes(StandardCharsets.UTF_8));z.closeEntry();}}
  check(BookText.text(new ByteArrayInputStream(buf.toByteArray()),"test.epub").equals("Первая\n\nВторая")); System.out.println("Book text tests passed");
 }
}
