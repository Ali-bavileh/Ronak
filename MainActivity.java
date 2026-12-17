package ir.bavileh.ronak;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(RonakNativePlugin.class);
        super.onCreate(savedInstanceState);
    }
}
