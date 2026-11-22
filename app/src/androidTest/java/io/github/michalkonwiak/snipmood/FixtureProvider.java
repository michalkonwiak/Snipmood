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
		} else if ("chat.png".equals(name)) {
			bitmap = chat();
		} else if ("settings.png".equals(name)) {
			bitmap = settings();
		} else if ("group.png".equals(name)) {
			bitmap = group();
		} else if ("post.png".equals(name)) {
			bitmap = post();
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

	/** A synthetic chat in a made-up app style: header, date, incoming and outgoing bubbles, input bar. */
	private static Bitmap chat() {
		Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.rgb(250, 250, 252));
		Canvas canvas = new Canvas(bitmap);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
		text.setTypeface(Typeface.DEFAULT_BOLD);
		text.setTextSize(44);
		fill.setColor(Color.rgb(120, 40, 160));
		canvas.drawRect(0, 0, 1080, 200, fill);
		text.setColor(Color.WHITE);
		canvas.drawText("Example Header Name", 60, 130, text);
		text.setColor(Color.rgb(120, 120, 130));
		text.setTextSize(34);
		canvas.drawText("Monday", 490, 330, text);
		text.setTextSize(44);
		String[] lines = {"hej widzimy sie jutro", "jasne o ktorej", "o osiemnastej pod kinem", "super do zobaczenia"};
		boolean[] mine = {false, true, false, true};
		int y = 420;
		for (int i = 0; i < lines.length; i++) {
			float width = text.measureText(lines[i]);
			float left = mine[i] ? 1080 - 60 - width - 64 : 60;
			fill.setColor(mine[i] ? Color.rgb(40, 110, 230) : Color.rgb(228, 228, 234));
			canvas.drawRoundRect(left, y, left + width + 64, y + 100, 40, 40, fill);
			text.setColor(mine[i] ? Color.WHITE : Color.rgb(20, 20, 24));
			canvas.drawText(lines[i], left + 32, y + 66, text);
			y += 160;
		}
		fill.setColor(Color.rgb(236, 236, 240));
		canvas.drawRoundRect(40, 2260, 1040, 2360, 50, 50, fill);
		text.setColor(Color.rgb(140, 140, 150));
		canvas.drawText("Message", 90, 2326, text);
		return bitmap;
	}

	/** A synthetic feed post in a made-up app style: header, gradient media, icons, likes, caption, comments link. */
	private static Bitmap post() {
		Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.WHITE);
		Canvas canvas = new Canvas(bitmap);
		Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
		text.setTypeface(Typeface.DEFAULT_BOLD);
		text.setTextSize(44);
		text.setColor(Color.rgb(16, 16, 20));
		canvas.drawText("Home", 40, 130, text);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		fill.setColor(Color.rgb(200, 120, 60));
		canvas.drawCircle(80, 300, 40, fill);
		canvas.drawText("examplemaker42", 140, 316, text);
		Paint media = new Paint();
		media.setShader(new android.graphics.LinearGradient(0, 380, 0, 1460, Color.rgb(230, 120, 80), Color.rgb(60, 40, 140), android.graphics.Shader.TileMode.CLAMP));
		canvas.drawRect(0, 380, 1080, 1460, media);
		fill.setColor(Color.rgb(250, 210, 120));
		canvas.drawCircle(700, 800, 200, fill);
		Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
		icon.setStyle(Paint.Style.STROKE);
		icon.setStrokeWidth(5);
		icon.setColor(Color.rgb(16, 16, 20));
		for (int i = 0; i < 3; i++) canvas.drawCircle(70 + i * 90, 1530, 30, icon);
		canvas.drawText("1 234 likes", 40, 1640, text);
		canvas.drawText("examplemaker42 sunset over the lake tonight", 40, 1720, text);
		text.setColor(Color.rgb(110, 110, 118));
		text.setTextSize(36);
		canvas.drawText("View all 12 comments", 40, 1800, text);
		canvas.drawText("2 hours ago", 40, 1860, text);
		return bitmap;
	}

	/** A synthetic group chat: two people with name labels above their bubbles, and outgoing replies. */
	private static Bitmap group() {
		Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.rgb(250, 250, 252));
		Canvas canvas = new Canvas(bitmap);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
		text.setTypeface(Typeface.DEFAULT_BOLD);
		fill.setColor(Color.rgb(40, 120, 90));
		canvas.drawRect(0, 0, 1080, 200, fill);
		text.setColor(Color.WHITE);
		text.setTextSize(44);
		canvas.drawText("Example Group", 60, 130, text);
		String[] names = {"Example Olaf", "Example Kuba", null, "Example Olaf"};
		String[] lines = {"kto jutro na rowery", "ja o ktorej", "jade tez", "po dziesiatej"};
		int y = 320;
		for (int i = 0; i < lines.length; i++) {
			boolean mine = names[i] == null;
			if (!mine) {
				text.setTextSize(32);
				text.setColor(Color.rgb(110, 110, 118));
				canvas.drawText(names[i], 80, y, text);
				y += 24;
			}
			text.setTextSize(44);
			float width = text.measureText(lines[i]);
			float left = mine ? 1080 - 60 - width - 64 : 60;
			fill.setColor(mine ? Color.rgb(40, 110, 230) : Color.rgb(228, 228, 234));
			canvas.drawRoundRect(left, y, left + width + 64, y + 100, 40, 40, fill);
			text.setColor(mine ? Color.WHITE : Color.rgb(20, 20, 24));
			canvas.drawText(lines[i], left + 32, y + 66, text);
			y += 180;
		}
		return bitmap;
	}

	/** A synthetic settings screen: a title, rows on cards with a label and a description, a navigation bar. */
	private static Bitmap settings() {
		Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.rgb(248, 248, 250));
		Canvas canvas = new Canvas(bitmap);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
		text.setTypeface(Typeface.DEFAULT_BOLD);
		text.setColor(Color.rgb(20, 20, 24));
		text.setTextSize(34);
		canvas.drawText("12:30", 40, 60, text);
		text.setTextSize(72);
		canvas.drawText("Settings", 56, 230, text);
		String[] labels = {"Display", "Battery", "Privacy", "Storage", "About phone"};
		String[] subs = {"Brightness and dark theme", "82 percent remaining", "Permissions and location", "Used space and cleanup", "Model and software version"};
		int y = 320;
		for (int i = 0; i < labels.length; i++) {
			fill.setColor(Color.WHITE);
			canvas.drawRoundRect(40, y, 1040, y + 170, 36, 36, fill);
			fill.setColor(Color.rgb(80 + i * 30, 120, 200 - i * 20));
			canvas.drawCircle(110, y + 85, 32, fill);
			text.setColor(Color.rgb(20, 20, 24));
			text.setTextSize(44);
			canvas.drawText(labels[i], 180, y + 70, text);
			text.setColor(Color.rgb(100, 100, 108));
			text.setTextSize(34);
			canvas.drawText(subs[i], 180, y + 125, text);
			y += 200;
		}
		return bitmap;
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
