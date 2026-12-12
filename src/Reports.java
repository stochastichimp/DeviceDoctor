package app.devicedoctor.local;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

public class Reports extends ContentProvider {
  public boolean onCreate() {
    return true;
  }

  public String getType(Uri u) {
    return u.toString().endsWith(".json") ? "application/json" : "text/html";
  }

  private File file(Uri u) {
    String name = u.getLastPathSegment();
    if (name == null || !name.matches("DeviceDoctor-[a-f0-9-]+[.](html|json)"))
      throw new SecurityException();
    return new File(getContext().getCacheDir(), name);
  }

  public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    if (!"r".equals(mode)) throw new SecurityException();
    return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
  }

  public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    File f = file(u);
    MatrixCursor c = new MatrixCursor(p == null ? new String[] {"_display_name", "_size"} : p);
    MatrixCursor.RowBuilder row = c.newRow();
    for (String key : c.getColumnNames())
      row.add(key.equals("_size") ? f.length() : key.equals("_display_name") ? f.getName() : null);
    return c;
  }

  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  public int update(Uri u, ContentValues v, String s, String[] a) {
    return 0;
  }

  public int delete(Uri u, String s, String[] a) {
    return 0;
  }
}
