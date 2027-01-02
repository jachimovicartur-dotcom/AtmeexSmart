package com.jachimovic.books;
import java.io.*;
import java.nio.charset.*;
import java.nio.*;
import java.util.*;
import java.util.zip.*;
import java.util.regex.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

public final class BookText {
    static final int LIMIT=20*1024*1024;
    static byte[] read(InputStream in,int cap)throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] a=new byte[8192];int n;
        while((n=in.read(a))!=-1){if(b.size()+n>cap)throw new IOException("Файл слишком большой");b.write(a,0,n);}return b.toByteArray();
    }
    static String decode(byte[] b){
        if(b.length>=2&&((b[0]&255)==255&&(b[1]&255)==254||(b[0]&255)==254&&(b[1]&255)==255))return new String(b,StandardCharsets.UTF_16);
        try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString().replaceFirst("^\\uFEFF","");}
        catch(CharacterCodingException e){return new String(b,Charset.forName("windows-1251"));}
    }
    static String clean(String s){return s.replace('\u00a0',' ').replaceAll("[\\r\\t ]+"," ").replaceAll(" *\\n *","\n").replaceAll("\\n{3,}","\n\n").trim();}
    static String html(String s) {
      s=s.replaceAll("(?is)<(script|style|head)\\b[^>]*>.*?</\\1\\s*>"," ").replaceAll("(?is)<!--.*?-->"," ").replaceAll("(?i)</?(?:p|div|h[1-6]|li|br|section|blockquote|title)\\b[^>]*>","\n").replaceAll("(?s)<[^>]*>"," ");
      Matcher m=Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp|mdash|ndash|laquo|raquo);").matcher(s);StringBuffer out=new StringBuffer();
      while(m.find()){String x=m.group(1),v=m.group();try{if(x.startsWith("#")){int c=x.startsWith("#x")?Integer.parseInt(x.substring(2),16):Integer.parseInt(x.substring(1));if(Character.isValidCodePoint(c))v=new String(Character.toChars(c));}else{switch(x){case "amp":v="&";break;case "lt":v="<";break;case "gt":v=">";break;case "quot":v="\"";break;case "apos":v="'";break;case "nbsp":v=" ";break;case "mdash":v="—";break;case "ndash":v="–";break;case "laquo":v="«";break;case "raquo":v="»";break;}}}catch(Exception ignored){}m.appendReplacement(out,Matcher.quoteReplacement(v));}m.appendTail(out);return clean(out.toString());
    }
    static Document xml(byte[] b)throws Exception {
      DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);f.setExpandEntityReferences(false);
      if(decode(b).toUpperCase(Locale.ROOT).contains("<!DOCTYPE"))throw new IOException("DTD не поддерживается");
      try{f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);}catch(ParserConfigurationException ignored){}
      try{f.setFeature("http://xml.org/sax/features/external-general-entities",false);}catch(ParserConfigurationException ignored){}
      try{f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);}catch(ParserConfigurationException ignored){}
      DocumentBuilder d=f.newDocumentBuilder();d.setEntityResolver((p,s)->new InputSource(new StringReader("")));
      return d.parse(new ByteArrayInputStream(b));
    }
    static String text(InputStream input,String name)throws Exception{
      String lower=name.toLowerCase(Locale.ROOT);if(lower.endsWith(".epub"))return epub(input);
      byte[] b=read(input,LIMIT);if(lower.endsWith(".fb2")){
        Document doc=xml(b);NodeList list=doc.getElementsByTagNameNS("*","body");StringBuilder result=new StringBuilder();for(int i=0;i<list.getLength();i++){NodeList p=((Element)list.item(i)).getElementsByTagNameNS("*","p");for(int j=0;j<p.getLength();j++)result.append(p.item(j).getTextContent()).append('\n');}return clean(result.toString());
      }if(lower.endsWith(".html")||lower.endsWith(".htm"))return html(decode(b));return clean(decode(b));
    }
    static String epub(InputStream in)throws Exception{
      Map<String,byte[]> entries=new HashMap<>();int total=0,count=0;try(ZipInputStream z=new ZipInputStream(in)){ZipEntry e;while((e=z.getNextEntry())!=null){if(++count>10000)throw new IOException("Слишком много файлов");String n=e.getName().toLowerCase(Locale.ROOT);if(!e.isDirectory()&&(n.endsWith(".xml")||n.endsWith(".opf")||n.endsWith(".html")||n.endsWith(".xhtml")||n.endsWith(".htm"))){byte[] b=read(z,LIMIT-total);total+=b.length;entries.put(e.getName(),b);}z.closeEntry();}}
      byte[] container=entries.get("META-INF/container.xml");if(container==null)throw new IOException("Некорректный EPUB");NodeList roots=xml(container).getElementsByTagNameNS("*","rootfile");if(roots.getLength()==0)throw new IOException("Нет оглавления");String opf=((Element)roots.item(0)).getAttribute("full-path");byte[] b=entries.get(opf);if(b==null)throw new IOException("Нет оглавления");Document d=xml(b);Map<String,String> hrefs=new HashMap<>();NodeList items=d.getElementsByTagNameNS("*","item");for(int i=0;i<items.getLength();i++){Element e=(Element)items.item(i);hrefs.put(e.getAttribute("id"),e.getAttribute("href"));}
      NodeList spine=d.getElementsByTagNameNS("*","itemref");StringBuilder result=new StringBuilder();java.net.URI base=new java.net.URI(null,null,"/"+opf,null);for(int i=0;i<spine.getLength();i++){String h=hrefs.get(((Element)spine.item(i)).getAttribute("idref"));if(h==null)continue;java.net.URI u=base.resolve(h).normalize();String path=u.getPath();if(path==null||!path.startsWith("/"))continue;byte[] v=entries.get(path.substring(1));if(v!=null)result.append(html(decode(v))).append("\n\n");if(result.length()>LIMIT)throw new IOException("Книга слишком большая");}
      return clean(result.toString());
    }
    public static List<String> split(String text){
      ArrayList<String> out=new ArrayList<>();String s=clean(text);int p=0;while(p<s.length()){int end=Math.min(p+340,s.length());if(end<s.length()){int natural=-1;for(int i=end-1;i>=p+100;i--){char c=s.charAt(i);if((c=='.'||c=='!'||c=='?'||c=='\n'||c=='…')&&(i+1==s.length()||Character.isWhitespace(s.charAt(i+1)))){natural=i+1;break;}}if(natural<0)for(int i=end-1;i>p+30;i--)if(Character.isWhitespace(s.charAt(i))){natural=i;break;}if(natural>p)end=natural;}
      if(end<s.length()&&end>p&&Character.isHighSurrogate(s.charAt(end-1)))end--;String part=s.substring(p,end).trim();if(!part.isEmpty())out.add(part);p=end;while(p<s.length()&&Character.isWhitespace(s.charAt(p)))p++;}return out;
    }
}
