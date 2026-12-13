package cn.pydorica.route;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;













public class CertProvider extends ContentProvider {
    
    public static final String AUTHORITY = "cn.pydorica.route.cert";

    
    static final String ASSET = "pydorica-ca.crt";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode == null ? "r" : mode)) {
            throw new FileNotFoundException("只读: " + uri);
        }
        
        
        File out = new File(getContext().getCacheDir(), ASSET);
        try (InputStream in = getContext().getAssets().open(ASSET);
             FileOutputStream fo = new FileOutputStream(out)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                fo.write(buf, 0, n);
            }
        } catch (IOException e) {
            throw new FileNotFoundException("读不到 assets/" + ASSET + "：" + e);
        }
        return ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    
    @Override
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return "application/x-x509-ca-cert";
    }

    @Override
    public Uri insert(Uri uri, ContentValues v) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String s, String[] a) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) {
        throw new UnsupportedOperationException();
    }
}
