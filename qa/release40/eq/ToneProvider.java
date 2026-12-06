package dev.hikoboshi.eqfixture;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import java.io.FileNotFoundException;
import java.io.IOException;
public class ToneProvider extends ContentProvider {
  @Override public boolean onCreate(){return true;}
  @Override public String getType(Uri uri){return "audio/mpeg";}
  @Override public AssetFileDescriptor openAssetFile(Uri uri,String mode) throws FileNotFoundException {
    if(!"r".equals(mode)||!"/fixture.mp3".equals(uri.getPath()))throw new FileNotFoundException();
    try{return getContext().getAssets().openFd("fixture.mp3");}
    catch(IOException e){throw new FileNotFoundException("Audio fixture not packaged");}
  }
  @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){return null;}
  @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
  @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
  @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
