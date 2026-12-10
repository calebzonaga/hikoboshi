package dev.kotoba.launcher;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.TimeZone;
import javax.imageio.*;

public final class PocketPhotoJpegTest {
  static void check(boolean ok) { if (!ok) throw new AssertionError(); }

  public static void main(String[] args) throws Exception {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    for (boolean progressive : new boolean[]{false,true}) {
      BufferedImage photo = new BufferedImage(32,24,BufferedImage.TYPE_INT_RGB);
      for (int y=0;y<24;y++) for (int x=0;x<32;x++) photo.setRGB(x,y,(x*7<<16)|(y*9<<8)|(x*y&255));
      ImageWriter writer=ImageIO.getImageWritersByFormatName("jpeg").next();
      ByteArrayOutputStream encoded=new ByteArrayOutputStream();
      try (javax.imageio.stream.ImageOutputStream io=ImageIO.createImageOutputStream(encoded)) {
        writer.setOutput(io);
        ImageWriteParam params=writer.getDefaultWriteParam();
        if(progressive)params.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        writer.write(null,new IIOImage(photo,null,null),params);
      } finally { writer.dispose(); }
      byte[] base=encoded.toByteArray();
      ByteArrayOutputStream tagged=new ByteArrayOutputStream();
      tagged.write(base,0,2);
      for(int i=0;i<16;i++)tag(tagged,0xe0+i);
      tagged.write(base,2,base.length-4);
      tag(tagged,0xfe); tag(tagged,0xe1);
      tagged.write(base,base.length-2,2);
      tagged.write("private-trailer".getBytes("US-ASCII"));
      byte[] input=tagged.toByteArray();
      ByteArrayOutputStream output=new ByteArrayOutputStream();
      PocketPhotoJpeg.write(input,input.length,1765324800000L,output);
      byte[] sanitized=output.toByteArray();
      String all=new String(sanitized,"ISO-8859-1");
      check(!all.contains("private") && all.indexOf("Exif")==6 && all.lastIndexOf("Exif")==6);
      check(all.contains("2025:12:10 00:00:00"));
      BufferedImage a=ImageIO.read(new ByteArrayInputStream(base)), b=ImageIO.read(new ByteArrayInputStream(sanitized));
      check(b.getWidth()==32 && b.getHeight()==24);
      check(Arrays.equals(a.getRGB(0,0,32,24,null,0,32),b.getRGB(0,0,32,24,null,0,32)));
      if(args.length>0)Files.write(Paths.get(args[0]+"/"+progressive+".jpg"),sanitized);
      try {
        PocketPhotoJpeg.write(input,base.length/2,0,new ByteArrayOutputStream());
        throw new AssertionError("Truncated file accepted");
      } catch(IOException expected) {}
    }
    System.out.println("PocketPhotoJpegTest passed");
  }

  private static void tag(ByteArrayOutputStream out,int marker) throws IOException {
    byte[] text="private-device-location-XMP".getBytes("US-ASCII");
    out.write(new byte[]{(byte)0xff,(byte)marker,0,(byte)(text.length+2)});
    out.write(text);
  }
}
