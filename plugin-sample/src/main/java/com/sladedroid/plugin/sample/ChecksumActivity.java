package com.sladedroid.plugin.sample;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

/**
 * Minimal SladeDroid plugin (op "custom").
 * Host sends: data = content:// URI of the input file (read grant), extra "output" = content:// URI to write (write grant),
 * extras "op" and "name". Plugin writes the result to "output" and answers RESULT_OK (+ optional extra "message").
 */
public class ChecksumActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent(), res = new Intent();
        try {
            Uri src = in.getData();
            Uri out = in.getParcelableExtra("output");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long n = 0;
            try (InputStream is = getContentResolver().openInputStream(src)) {
                byte[] buf = new byte[65536];
                int k;
                while ((k = is.read(buf)) > 0) { md.update(buf, 0, k); n += k; }
            }
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest()) sb.append(String.format("%02x", x));
            String text = "name:   " + in.getStringExtra("name") + "\nsize:   " + n + " bytes\nsha256: " + sb + "\n";
            if (out != null) {
                try (OutputStream os = getContentResolver().openOutputStream(out, "wt")) { os.write(text.getBytes("UTF-8")); }
            }
            res.putExtra("message", "SHA-256 " + sb.substring(0, 12) + "...");
            setResult(RESULT_OK, res);
        } catch (Exception e) {
            res.putExtra("message", String.valueOf(e));
            setResult(RESULT_CANCELED, res);
        }
        finish();   // Theme.NoDisplay: must finish before onCreate returns control to the system
    }
}
