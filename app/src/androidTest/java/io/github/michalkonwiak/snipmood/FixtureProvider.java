package io.github.michalkonwiak.snipmood;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serves generated PNG fixtures to the app under test as another app would share them.
 * Written in Java because it runs in the test APK's own process, which has no Kotlin runtime.
 */
public final class FixtureProvider extends ContentProvider {
	public static final String AUTHORITY = "io.github.michalkonwiak.snipmood.test.fixtures";
	private static final Pattern NAME = Pattern.compile("(?:[A-Za-z0-9]+-)*?(white|green)-(\\d+)x(\\d+)\\.png");

	public static Uri uri(String name) {
		return Uri.parse("content://" + AUTHORITY + "/" + name);
	}

	public static byte[] fixturePng(String name) {
		Bitmap bitmap;
		if ("smart-hide.png".equals(name)) {
			bitmap = Bitmap.createBitmap(1080, 640, Bitmap.Config.ARGB_8888);
			bitmap.eraseColor(Color.WHITE);
			Canvas canvas = new Canvas(bitmap);
			Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
			paint.setColor(Color.BLACK);
			paint.setTextSize(44);
			paint.setTypeface(Typeface.DEFAULT_BOLD);
			canvas.drawText("sample.one@example.com", 60, 150, paint);
			canvas.drawText("sample.two@example.com", 60, 310, paint);
			canvas.drawText("example.net", 60, 470, paint);
		} else {
			Matcher match = NAME.matcher(name);
			if (!match.matches()) throw new IllegalArgumentException("unknown fixture " + name);
			bitmap = Bitmap.createBitmap(Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)), Bitmap.Config.ARGB_8888);
			bitmap.eraseColor("white".equals(match.group(1)) ? Color.WHITE : Color.rgb(30, 160, 90));
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
		return out.toByteArray();
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	@Override
	public String getType(Uri uri) {
		return "image/png";
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
		byte[] bytes = fixturePng(uri.getLastPathSegment());
		ParcelFileDescriptor[] pipe;
		try {
			pipe = ParcelFileDescriptor.createReliablePipe();
		} catch (IOException e) {
			throw new java.io.FileNotFoundException(e.getMessage());
		}
		ParcelFileDescriptor write = pipe[1];
		new Thread(() -> {
			try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(write)) {
				out.write(bytes);
			} catch (IOException ignored) {
			}
		}).start();
		return pipe[0];
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
		return null;
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		return null;
	}

	@Override
	public int delete(Uri uri, String selection, String[] args) {
		return 0;
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] args) {
		return 0;
	}
}
