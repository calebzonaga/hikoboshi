package qa.hikoboshi.mediafixture;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

public final class PlayerActivity extends Activity {
  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    TextView view = new TextView(this);
    view.setText("Hikoboshi QA Fixture · local synthetic player");
    view.setTextSize(25);
    setContentView(view);
    forward(getIntent());
  }
  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    forward(intent);
  }
  private void forward(Intent incoming) {
    Intent intent = new Intent(this, PlayerService.class);
    if (incoming != null && incoming.getStringExtra("command") != null) {
      intent.putExtra("command", incoming.getStringExtra("command"));
      intent.putExtra("position", incoming.getLongExtra("position", 45_000L));
    }
    startForegroundService(intent);
  }
}
