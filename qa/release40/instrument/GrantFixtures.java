package qa.hikoboshi.backup40;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
public final class GrantFixtures extends Activity {
  @Override protected void onCreate(Bundle state){
    super.onCreate(state);
    grantUriPermission("dev.kotoba.launcher.next",Uri.parse("content://qa.hikoboshi.backup40.fixtures"),
        Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        |Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    finish();
  }
}
