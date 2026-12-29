package org.fossify.contacts.fork;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/**
 * Plays another app that asks Contacts for something, and logs the answer it gets under "ForkCaller".
 * It is in the test APK, so it has its own package and no permission to read contacts. In Java
 * because that APK has no Kotlin library of its own.
 *
 * <pre>
 * adb shell am start -n org.fossify.contacts.debug.test/org.fossify.contacts.fork.CallerActivity \
 *     --es action android.intent.action.PICK --es data content://com.android.contacts/data/phones
 * </pre>
 *
 * "type" sets the mime type, and every other text extra is passed on.
 */
public class CallerActivity extends Activity {
    private static final String TAG = "ForkCaller";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) return;
        Intent asked = getIntent();
        Intent request = new Intent(asked.getStringExtra("action"));
        String data = asked.getStringExtra("data");
        String type = asked.getStringExtra("type");
        if (data != null && type != null) request.setDataAndType(Uri.parse(data), type);
        else if (data != null) request.setData(Uri.parse(data));
        else if (type != null) request.setType(type);
        Bundle extras = asked.getExtras();
        for (String key : extras.keySet()) {
            if (!key.equals("action") && !key.equals("data") && !key.equals("type")) request.putExtra(key, extras.getString(key));
        }
        // Only this app, so no other contacts app on the device can answer.
        request.setPackage("org.fossify.contacts.debug");
        startActivityForResult(request, 1);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        Uri uri = data == null ? null : data.getData();
        Log.i(TAG, "result=" + resultCode + " data=" + uri);
        if (uri != null) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    for (String column : new String[]{"display_name", "data1", "mimetype"}) {
                        int index = cursor.getColumnIndex(column);
                        if (index >= 0) Log.i(TAG, column + "=" + cursor.getString(index));
                    }
                }
            } catch (Exception e) {
                Log.i(TAG, "can't read it: " + e);
            }
        }
        finish();
    }
}
