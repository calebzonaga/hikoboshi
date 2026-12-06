package dev.hikoboshi.eqfixture;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
public class GrantTone extends Activity {
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    grantUriPermission("dev.kotoba.launcher.next",
        Uri.parse("content://dev.hikoboshi.eqfixture.tone/fixture.mp3"),
        Intent.FLAG_GRANT_READ_URI_PERMISSION);
    finish();
  }
}
