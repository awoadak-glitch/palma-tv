package com.palma.vision.tv;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

public final class UpdateProvider extends ContentProvider {
    static final String MIME = "application/vnd.android.package-archive";
    static final Uri APK = Uri.parse("content://com.palma.vision.tv.updates/movieverse.apk");
    static File target(Context c) {return new File(c.getCacheDir(),"movieverse.apk");}
    public boolean onCreate(){return true;}
    public String getType(Uri uri){return APK.equals(uri) ? MIME : null;}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!APK.equals(uri)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(target(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        if(!APK.equals(uri))return null;
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(cols);MatrixCursor.RowBuilder row=c.newRow();
        for(String col:cols) {
            if(OpenableColumns.DISPLAY_NAME.equals(col))row.add("movieverse.apk");
            else if(OpenableColumns.SIZE.equals(col))row.add(target(getContext()).length());
            else row.add(null);
        }
        return c;
    }
    public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
    public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
