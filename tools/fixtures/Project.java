package test.phone;

public class Project extends android.app.Activity {
    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        android.util.Log.i("GvaTestPhone", "Opened " + getPackageName());
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText("Projection test · " + getPackageName());
        setContentView(label);
    }
}
