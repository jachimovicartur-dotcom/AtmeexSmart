package com.jachimovic.books;
import android.content.Context;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.util.*;
final class PdfRead {
 static List<String> passages(Context c,InputStream in)throws Exception{
  PDFBoxResourceLoader.init(c.getApplicationContext());
  byte[] bytes=BookText.read(in,BookText.LIMIT);
  try(PDDocument doc=PDDocument.load(bytes)){
   if(!doc.getCurrentAccessPermission().canExtractContent()&&!doc.getCurrentAccessPermission().canExtractForAccessibility())throw new IOException("PDF не разрешает озвучивание текста");
   if(doc.getNumberOfPages()>2000)throw new IOException("PDF слишком большой");
   PDFTextStripper stripper=new PDFTextStripper();stripper.setSortByPosition(true);
   String text=stripper.getText(doc).replace("\u00ad","").replace("\u0002","").replaceAll("(?U)(\\p{L})[-‐]\\s*\\r?\\n\\s*(\\p{L})","$1$2");
   List<String> chunks=BookText.split(text);if(chunks.isEmpty())throw new IOException("PDF не содержит распознаваемого текста");
   return chunks;
  }
 }
}
