package com.jachimovic.books;
import android.content.*;import android.net.Uri;import org.json.*;import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;
final class BookStore{
 static android.content.SharedPreferences p(Context c){return c.getSharedPreferences("books_v1",0);}
 static class Book{
  String id,title,kind,source;int total;
  Book(String id,String title,String kind,String source,int total){this.id=id;this.title=title;this.kind=kind;this.source=source;this.total=total;}
  JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("title",title).put("kind",kind).put("source",source).put("total",total);}
 }
 static List<Book> books(Context c){ArrayList<Book> a=new ArrayList<>();try{JSONArray j=new JSONArray(p(c).getString("library","[]"));for(int i=0;i<j.length();i++){JSONObject o=j.getJSONObject(i);a.add(new Book(o.getString("id"),o.getString("title"),o.getString("kind"),o.getString("source"),o.optInt("total")));}}catch(Exception ignored){}return a;}
 static Book get(Context c,String id){for(Book b:books(c))if(b.id.equals(id))return b;return null;}
 static synchronized void add(Context c,Book b)throws Exception{List<Book> a=books(c);a.add(b);save(c,a);}
 static synchronized void remove(Context c,String id)throws Exception{List<Book> a=books(c);Iterator<Book> i=a.iterator();while(i.hasNext()){Book b=i.next();if(b.id.equals(id)){if(b.kind.equals("link")){}else if(b.source.startsWith("asset:")){}else if(b.source.startsWith("pdf:")){try{c.getContentResolver().releasePersistableUriPermission(Uri.parse(b.source.substring(4)),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}}else if(b.kind.equals("text"))new File(c.getFilesDir(),b.source).delete();else try{c.getContentResolver().releasePersistableUriPermission(Uri.parse(b.source),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}i.remove();}}save(c,a);p(c).edit().remove("pos:"+id).remove("len:"+id).remove("mark:"+id).apply();}
 static void save(Context c,List<Book>a)throws Exception{JSONArray j=new JSONArray();for(Book b:a)j.put(b.json());p(c).edit().putString("library",j.toString()).apply();}
 static int pos(Context c,String id){return p(c).getInt("pos:"+id,0);}
 static int len(Context c,Book b){return p(c).getInt("len:"+b.id,b.total);}
 static void position(Context c,String id,int pos,int len){p(c).edit().putInt("pos:"+id,pos).putInt("len:"+id,len).apply();}
 static List<String> chunks(Context c,Book b)throws IOException{
  if(b.source.startsWith("asset:")||b.source.startsWith("pdf:")){
   try(InputStream in=b.source.startsWith("asset:")?c.getAssets().open(b.source.substring(6)):c.getContentResolver().openInputStream(Uri.parse(b.source.substring(4)))){if(in==null)throw new IOException("Файл недоступен");return PdfRead.passages(c,in);}
   catch(Exception e){throw new IOException(e.getMessage()==null?"Не удалось прочитать PDF":e.getMessage(),e);}
  }
  try(InputStream in=new FileInputStream(new File(c.getFilesDir(),b.source))){return BookText.split(new String(BookText.read(in,BookText.LIMIT),StandardCharsets.UTF_8));}
 }
 static Book textBook(Context c,String title,String text)throws Exception{List<String> chunks=BookText.split(text);if(chunks.isEmpty())throw new IOException("Книга не содержит текста");byte[] bytes=text.getBytes(StandardCharsets.UTF_8);if(bytes.length>BookText.LIMIT)throw new IOException("Текст слишком большой");String id=UUID.randomUUID().toString(),file="text_"+id+".txt";try(FileOutputStream o=c.openFileOutput(file,0)){o.write(bytes);}Book b=new Book(id,title,"text",file,chunks.size());add(c,b);return b;}
}
