package id.jiplak.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.security.MessageDigest;

// Jiplak AR v2.5 — clean-room: kode, ikon, dan UI ditulis sendiri.
// Tanpa iklan, tanpa internet, tanpa gambar bawaan.
public class MainActivity extends Activity {
    private static final int REQ_GALLERY = 11;
    private static final int REQ_CAPTURE = 12;
    private static final int REQ_CAMERA_PERM = 13;
    private static final int REQ_STORAGE = 15;
    private static final int SAVE_PHOTO = 1;
    private static final int SAVE_VIDEO = 2;
    private static final int MAX_SIDE = 2048;

    private static final int MODE_CAMERA = 1;
    private static final int MODE_SCREEN = 2;

    private static final int SLIDER_NONE = 0;
    private static final int SLIDER_DARKNESS = 1;   // transparansi overlay (mode kamera)
    private static final int SLIDER_BRIGHTNESS = 2; // kecerahan layar (mode layar)
    private static final int SLIDER_OUTLINE = 3;    // kekuatan garis outline
    private static final int SLIDER_ZOOM = 4;       // zoom kamera (mode kamera)

    private static final int COLOR_DARK = 0xFF222222;
    private static final int COLOR_ACCENT = 0xFF2B3BFF;
    private static final int COLOR_CARD = 0xFFE3E6FF;
    // palet beranda gelap ala SwayWall
    private static final int HOME_BG = 0xFF0E1319;
    private static final int HOME_SURFACE = 0xFF171F29;
    private static final int HOME_SURFACE2 = 0xFF1F2A38;
    private static final int HOME_TEXT = 0xFFF2F6FA;
    private static final int HOME_MUTED = 0xFF9FB0C1;
    private static final int HOME_ACCENT = 0xFF63B8E6;

    private Bitmap refBitmap;
    private File captureFile;
    private int pendingMode = MODE_CAMERA;
    private boolean pickingFromTrace = false;
    private int selectedMode = MODE_CAMERA;
    private boolean refFromSaved = false;
    private boolean refAlreadySaved = false; // foto ini sudah masuk Tersimpan
    private View saveToolView;
    private String lang = "id";
    private String currentScreen = "home";

    // --- layar lacak ---
    private int traceMode = MODE_CAMERA;
    private TextureView textureView;
    private ImageView overlay;
    private Matrix overlayMatrix = new Matrix();
    private Matrix savedMatrix = new Matrix();
    private boolean overlayLocked = false;
    private float overlayAlpha = 0.5f;
    private boolean overlayFitted = false;
    private View topBar, bottomContainer, unlockPill, toolPanel, floatRowView, lockFloatBtn;
    private float screenBrightness = 1.0f;
    private boolean outlineOn = false;
    private int outlineStrength = 50; // 0..100, 50 = ambang Sobel 18, gain 3.0
    private Bitmap outlineBitmap;
    private View screenBg;
    private float camZoom = 1f;
    private float maxZoom = 1f;
    private Rect activeArray;
    private Size previewSize;

    // slider dinamis di atas panel alat
    private LinearLayout sliderRow;
    private TextView sliderLabel;
    private SeekBar sliderBar;
    private int sliderKind = SLIDER_NONE;
    private View darknessTool, outlineTool;

    // gestur
    private static final int GEST_NONE = 0, GEST_DRAG = 1, GEST_PINCH = 2;
    private int gestMode = GEST_NONE;
    private PointF startPt = new PointF();
    private PointF midPt = new PointF();
    private float oldDist = 1f, oldRot = 0f;

    // kamera
    private CameraManager camManager;
    private CameraDevice camDevice;
    private CameraCaptureSession camSession;
    private CaptureRequest.Builder previewBuilder;
    private String camId;
    private int lensFacing = CameraCharacteristics.LENS_FACING_BACK;
    private boolean torchOn = false;
    private boolean flashAvailable = false;
    private int sensorOrientation = 0;
    private HandlerThread bgThread;
    private Handler bgHandler;
    private ImageView flashBtn, videoBtn;

    // rekam progres: preview kamera saja (tanpa overlay), tanpa audio
    private MediaRecorder recorder;
    private Surface recordSurface;
    private boolean recording = false;
    private boolean recordStarting = false;
    private File recordFile;      // jalur file (Android 9 ke bawah)
    private Uri recordUri;        // entri MediaStore (Android 10+)
    private ParcelFileDescriptor recordFd;
    private int pendingSaveAction = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SharedPreferences prefs = getSharedPreferences("jiplak", MODE_PRIVATE);
        lang = prefs.getString("lang", null);
        if (lang == null) {
            String sys = Locale.getDefault().getLanguage();
            lang = "id";
            for (String code : Lang.CODES) if (code.equals(sys)) lang = sys;
        }
        selectedMode = prefs.getInt("selected_mode", MODE_CAMERA);
        if (prefs.getBoolean("capture_pending", false)) {
            prefs.edit().putBoolean("capture_pending", false).apply();
            File cap = new File(getFilesDir(), "capture.jpg");
            if (cap.exists() && cap.length() > 0) {
                captureFile = cap;
                if (finishCapture()) return;
            }
        }
        showHome();
    }

    private boolean finishCapture() {
        try {
            Bitmap bm = decodeDownsampled(captureFile.getAbsolutePath());
            if (bm == null) return false;
            saveBitmapJpg(bm, lastFile());
            bm.recycle();
            loadRef(lastFile());
            refFromSaved = false;
            refAlreadySaved = false;
            if (pickingFromTrace) { pickingFromTrace = false; enterTrace(traceMode == 0 ? selectedMode : traceMode); }
            else showModePicker();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ================= BANTUAN UI =================
    private GradientDrawable roundedBg(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(Math.round(radiusDp)));
        return g;
    }

    private GradientDrawable roundedBg(int color, float radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable g = roundedBg(color, radiusDp);
        g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    // Alat di panel bawah: ikon di atas, label kecil di bawah.
    private LinearLayout toolItem(int iconRes, String label, View.OnClickListener l) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4), dp(8), dp(4), dp(6));
        item.setLayoutParams(new LinearLayout.LayoutParams(dp(68), ViewGroup.LayoutParams.WRAP_CONTENT));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));
        item.addView(iv);
        TextView tv = new TextView(this);
        tv.setText(tr(label));
        tv.setTextSize(11);
        tv.setTextColor(COLOR_DARK);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(3), 0, 0);
        item.addView(tv);
        item.setTag(new Object[]{iv, tv});
        item.setOnClickListener(l);
        return item;
    }

    private void setToolActive(View tool, boolean active) {
        if (tool == null || tool.getTag() == null) return;
        Object[] parts = (Object[]) tool.getTag();
        ((ImageView) parts[0]).setColorFilter(active ? COLOR_ACCENT : COLOR_DARK);
        ((TextView) parts[1]).setTextColor(active ? COLOR_ACCENT : COLOR_DARK);
    }

    // Tombol melayang membulat tembus pandang dengan ikon.
    private ImageView floatingBtn(int iconRes, int bgColor, int tint, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        iv.setBackground(roundedBg(bgColor, 14));
        iv.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(50), dp(50));
        lp.setMargins(dp(4), 0, dp(4), 0);
        iv.setLayoutParams(lp);
        iv.setOnClickListener(l);
        return iv;
    }

    // ================= HOME =================
    // Beranda kartu gelap ala SwayWall: pilih gambar dulu (tiga kartu sumber).
    private void showHome() {
        currentScreen = "home";
        stopRecording(true, false);
        closeCamera();
        applyBrightness(-1f); // kembali ke kecerahan sistem
        overlayLocked = false;
        traceMode = 0;
        textureView = null;
        overlay = null;
        pickingFromTrace = false;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(dp(20), dp(28), dp(20), dp(24));
        root.setBackgroundColor(HOME_BG);

        LinearLayout homeHead = new LinearLayout(this);
        homeHead.setOrientation(LinearLayout.HORIZONTAL);
        homeHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Jiplak AR");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(HOME_TEXT);
        homeHead.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        homeHead.addView(flagButton());
        root.addView(homeHead);

        TextView desc = new TextView(this);
        desc.setText(tr("Pilih gambar dulu, lalu tentukan cara menjiplaknya."));
        desc.setTextSize(14);
        desc.setTextColor(HOME_MUTED);
        desc.setPadding(0, dp(8), 0, dp(20));
        root.addView(desc);

        View cardCam = homeSourceCard(R.drawable.ic_camera, "Ambil Foto",
                "Foto gambar referensi sekarang dengan kamera ponsel.",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { takePhoto(); }
                });
        root.addView(cardCam);
        View gap1 = new View(this);
        gap1.setLayoutParams(new LinearLayout.LayoutParams(1, dp(14)));
        root.addView(gap1);
        View cardGal = homeSourceCard(R.drawable.ic_photo, "Galeri",
                "Pilih gambar dari galeri ponsel.",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { pickFromGallery(); }
                });
        root.addView(cardGal);
        View gap2 = new View(this);
        gap2.setLayoutParams(new LinearLayout.LayoutParams(1, dp(14)));
        root.addView(gap2);
        View cardSaved = homeSourceCard(R.drawable.ic_bookmark, "Tersimpan",
                "Gambar yang pernah kamu simpan di aplikasi ini.",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showSaved(); }
                });
        root.addView(cardSaved);

        setContentView(root);
        animateIn(homeHead, 14, 0);
        animateIn(desc, 14, 60);
        animateIn(cardCam, 22, 110);
        animateIn(cardGal, 22, 180);
        animateIn(cardSaved, 22, 250);
    }

    // Kartu sumber gambar di beranda (gaya gelap ala SwayWall).
    private LinearLayout homeSourceCard(int iconRes, String title, String desc, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundedBg(HOME_SURFACE, 24));
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(HOME_ACCENT);
        iv.setBackground(roundedBg(HOME_SURFACE2, 18));
        iv.setPadding(dp(16), dp(16), dp(16), dp(16));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(76), dp(76)));
        card.addView(iv);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(18), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(tr(title));
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(HOME_TEXT);
        texts.addView(t);
        TextView d = new TextView(this);
        d.setText(tr(desc));
        d.setTextSize(14);
        d.setTextColor(HOME_MUTED);
        d.setPadding(0, dp(4), 0, 0);
        texts.addView(d);
        card.addView(texts);
        card.setOnClickListener(l);
        return card;
    }

    // Setelah gambar dipilih: pratinjau besar + dua kartu mode sama besar.
    private void showModePicker() {
        if (refBitmap == null) { showHome(); return; }
        currentScreen = "mode";
        stopRecording(true, false);
        closeCamera();
        applyBrightness(-1f);
        overlayLocked = false;
        traceMode = 0;
        textureView = null;
        overlay = null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(dp(20), dp(20), dp(20), dp(24));
        root.setBackgroundColor(HOME_BG);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(HOME_TEXT);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        back.setPadding(dp(4), dp(4), dp(4), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHome(); }
        });
        head.addView(back);
        TextView title = new TextView(this);
        title.setText(tr("  Gambar terpilih"));
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(HOME_TEXT);
        head.addView(title);
        root.addView(head);

        // pratinjau hasil jepretan / gambar terpilih
        FrameLayout previewBox = new FrameLayout(this);
        previewBox.setBackground(roundedBg(HOME_SURFACE, 20));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        pbLp.setMargins(0, dp(16), 0, dp(16));
        previewBox.setLayoutParams(pbLp);
        ImageView preview = new ImageView(this);
        preview.setImageBitmap(refBitmap);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setPadding(dp(12), dp(12), dp(12), dp(12));
        preview.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        previewBox.addView(preview);
        root.addView(previewBox);

        TextView ask = new TextView(this);
        ask.setText(tr("Mau menjiplak dengan cara yang mana?"));
        ask.setTextSize(15);
        ask.setTypeface(Typeface.DEFAULT_BOLD);
        ask.setTextColor(HOME_TEXT);
        ask.setPadding(0, 0, 0, dp(12));
        root.addView(ask);

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        cards.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(196)));
        final LinearLayout[] modeCards = new LinearLayout[2];
        modeCards[0] = modePickCard(MODE_CAMERA, "Menggambar dengan Kamera",
                "Gambar tembus pandang di atas kertas.");
        modeCards[1] = modePickCard(MODE_SCREEN, "Menggambar di Layar",
                "Kertas diletakkan di atas layar.");
        View cardGap = new View(this);
        cardGap.setLayoutParams(new LinearLayout.LayoutParams(dp(14), 1));
        cards.addView(modeCards[0]);
        cards.addView(cardGap);
        cards.addView(modeCards[1]);
        root.addView(cards);
        final Runnable refreshCards = new Runnable() {
            @Override public void run() {
                modeCards[0].setBackground(selectedMode == MODE_CAMERA
                        ? roundedBg(HOME_SURFACE2, 20, HOME_ACCENT, 2)
                        : roundedBg(HOME_SURFACE, 20));
                modeCards[1].setBackground(selectedMode == MODE_SCREEN
                        ? roundedBg(HOME_SURFACE2, 20, HOME_ACCENT, 2)
                        : roundedBg(HOME_SURFACE, 20));
            }
        };
        modeCards[0].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                selectedMode = MODE_CAMERA;
                getSharedPreferences("jiplak", MODE_PRIVATE).edit()
                        .putInt("selected_mode", selectedMode).apply();
                refreshCards.run();
            }
        });
        modeCards[1].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                selectedMode = MODE_SCREEN;
                getSharedPreferences("jiplak", MODE_PRIVATE).edit()
                        .putInt("selected_mode", selectedMode).apply();
                refreshCards.run();
            }
        });
        refreshCards.run();

        Button go = new Button(this);
        go.setText(tr("Lanjutkan"));
        go.setTextSize(16);
        go.setAllCaps(false);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setTextColor(Color.WHITE);
        go.setBackground(roundedBg(COLOR_ACCENT, 16));
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        goLp.setMargins(0, dp(16), 0, 0);
        go.setLayoutParams(goLp);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { enterTrace(selectedMode); }
        });
        root.addView(go);
        setContentView(root);
        animateIn(head, 12, 0);
        animateIn(previewBox, 18, 70);
        animateIn(cards, 22, 150);
        animateIn(go, 18, 230);
    }

    private LinearLayout modePickCard(int mode, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBg(HOME_SURFACE, 20));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        GuideView guide = new GuideView(mode);
        guide.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        card.addView(guide);
        TextView t = new TextView(this);
        t.setText(tr(title));
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(HOME_TEXT);
        t.setPadding(0, dp(10), 0, dp(2));
        card.addView(t);
        TextView d = new TextView(this);
        d.setText(tr(desc));
        d.setTextSize(12);
        d.setTextColor(HOME_MUTED);
        card.addView(d);
        return card;
    }

    // Ilustrasi panduan digambar sendiri dengan Canvas (ala kartu SwayWall).
    private class GuideView extends View {
        private final int mode;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        GuideView(int mode) { super(MainActivity.this); this.mode = mode; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = dp(16);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, w, h, 0xFF274B73, 0xFF101C2B, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
            p.setShader(null);
            if (mode == MODE_CAMERA) drawCameraGuide(canvas, w, h);
            else drawScreenGuide(canvas, w, h);
        }

        private void sketchLines(Canvas canvas, float x, float y, float w, int color, float alpha) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(color);
            p.setAlpha(Math.round(255 * alpha));
            Path path = new Path();
            path.moveTo(x, y);
            path.cubicTo(x + w * 0.25f, y - dp(16), x + w * 0.4f, y + dp(10), x + w * 0.6f, y - dp(6));
            path.cubicTo(x + w * 0.78f, y - dp(18), x + w * 0.9f, y + dp(4), x + w, y - dp(4));
            canvas.drawPath(path, p);
            canvas.drawCircle(x + w * 0.78f, y - dp(26), dp(7), p);
            p.setAlpha(255);
        }

        private void pencil(Canvas canvas, float x, float y, float len) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(38);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFC93C);
            canvas.drawRect(0, -dp(4), len, dp(4), p);
            p.setColor(0xFFF2D8B3);
            Path tip = new Path();
            tip.moveTo(len, -dp(4)); tip.lineTo(len + dp(12), 0); tip.lineTo(len, dp(4)); tip.close();
            canvas.drawPath(tip, p);
            p.setColor(0xFF222222);
            Path lead = new Path();
            lead.moveTo(len + dp(8), -dp(3) / 2f); lead.lineTo(len + dp(12), 0); lead.lineTo(len + dp(8), dp(3) / 2f); lead.close();
            canvas.drawPath(lead, p);
            p.setColor(0xFFE2574C);
            canvas.drawRect(-dp(7), -dp(4), 0, dp(4), p);
            canvas.restore();
        }

        private void phone(Canvas canvas, float cx, float cy, float pw, float ph, float tilt) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(tilt);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF0B2233);
            canvas.drawRoundRect(new RectF(-pw / 2, -ph / 2, pw / 2, ph / 2), dp(12), dp(12), p);
            p.setColor(0xFFBFE3F5);
            canvas.drawRoundRect(new RectF(-pw / 2 + dp(5), -ph / 2 + dp(10), pw / 2 - dp(5), ph / 2 - dp(10)),
                    dp(7), dp(7), p);
            // gambar di layar: matahari + gunung
            p.setColor(0xFFF6C9D8);
            canvas.drawCircle(pw * 0.18f, -ph * 0.24f, dp(9), p);
            p.setColor(0xFF63B8E6);
            Path m = new Path();
            m.moveTo(-pw / 2 + dp(5), ph * 0.22f);
            m.lineTo(-pw * 0.12f, -ph * 0.08f);
            m.lineTo(pw * 0.08f, ph * 0.08f);
            m.lineTo(pw * 0.24f, -ph * 0.02f);
            m.lineTo(pw / 2 - dp(5), ph * 0.22f);
            m.close();
            canvas.drawPath(m, p);
            sketchLines(canvas, -pw * 0.32f, ph * 0.3f, pw * 0.64f, 0xFF274B73, 0.75f);
            canvas.restore();
        }

        private void drawCameraGuide(Canvas canvas, float w, float h) {
            // kertas di bawah
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF4F1EA);
            float paperW = w * 0.72f, paperH = h * 0.34f;
            float px = (w - paperW) / 2, py = h - paperH - dp(10);
            canvas.drawRoundRect(new RectF(px, py, px + paperW, py + paperH), dp(6), dp(6), p);
            sketchLines(canvas, px + paperW * 0.18f, py + paperH * 0.55f, paperW * 0.64f, 0xFF8A94A6, 0.9f);
            // HP melayang miring di atas kertas
            phone(canvas, w * 0.46f, h * 0.4f, Math.min(w * 0.34f, dp(120)), h * 0.72f, -9);
            pencil(canvas, w * 0.62f, h * 0.78f, dp(52));
        }

        private void drawScreenGuide(Canvas canvas, float w, float h) {
            // HP besar layar penuh
            phone(canvas, w * 0.42f, h * 0.5f, Math.min(w * 0.42f, dp(150)), h * 0.88f, 0);
            // kertas tembus pandang di atas layar
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF4F1EA);
            p.setAlpha(215);
            float paperW = w * 0.46f, paperH = h * 0.52f;
            float px = w * 0.5f, py = h * 0.34f;
            canvas.save();
            canvas.rotate(4, px + paperW / 2, py + paperH / 2);
            canvas.drawRoundRect(new RectF(px, py, px + paperW, py + paperH), dp(6), dp(6), p);
            p.setAlpha(255);
            sketchLines(canvas, px + paperW * 0.16f, py + paperH * 0.5f, paperW * 0.68f, 0xFF5B6B7F, 0.95f);
            canvas.restore();
            pencil(canvas, w * 0.7f, h * 0.82f, dp(52));
        }
    }

    // Koleksi foto tersimpan (files/saved/): ketuk untuk memakai, tekan lama untuk hapus.
    private File savedDir() {
        File d = new File(getFilesDir(), "saved");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private void showSaved() {
        currentScreen = "saved";
        stopRecording(true, false);
        closeCamera();
        applyBrightness(-1f);
        overlayLocked = false;
        traceMode = 0;
        textureView = null;
        overlay = null;
        pickingFromTrace = false;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(dp(20), dp(16), dp(20), dp(20));
        root.setBackgroundColor(HOME_BG);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(HOME_TEXT);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        back.setPadding(dp(4), dp(4), dp(4), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHome(); }
        });
        head.addView(back);
        TextView title = new TextView(this);
        title.setText(tr("  Foto Tersimpan"));
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(HOME_TEXT);
        head.addView(title);
        root.addView(head);

        dedupeSaved();
        File[] files = savedDir().listFiles();
        final java.util.List<File> list = new ArrayList<File>();
        if (files != null) {
            for (File f : files) if (f.isFile() && f.getName().endsWith(".jpg")) list.add(f);
        }
        Collections.sort(list, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });

        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(tr("Belum ada foto tersimpan.\n\nPilih foto dari Galeri atau Kamera, lalu ketuk alat Simpan di layar lacak untuk menyimpannya ke sini."));
            empty.setTextSize(14);
            empty.setTextColor(HOME_MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            root.addView(empty);
            setContentView(root);
            return;
        }

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, dp(14), 0, 0);
        sv.addView(grid);
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            final File f = list.get(i);
            ImageView thumb = new ImageView(this);
            Bitmap bm = decodeDownsampled(f.getAbsolutePath(), 320);
            if (bm != null) thumb.setImageBitmap(bm);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(roundedBg(HOME_SURFACE2, 12));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(118), 1f);
            tlp.setMargins(dp(4), dp(4), dp(4), dp(4));
            thumb.setLayoutParams(tlp);
            thumb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    refFromSaved = true;
                    refAlreadySaved = false;
                    loadRef(f);
                    if (refBitmap != null) {
                        try { saveBitmapJpg(refBitmap, lastFile()); } catch (Exception ignored) {}
                    }
                    showModePicker();
                }
            });
            thumb.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(tr("Hapus foto tersimpan?"))
                            .setMessage(tr("Foto ini akan dihapus dari koleksi tersimpan."))
                            .setPositiveButton(tr("Hapus"), new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    f.delete();
                                    toast("Foto tersimpan dihapus.");
                                    showSaved();
                                }
                            })
                            .setNegativeButton(tr("Batal"), null)
                            .show();
                    return true;
                }
            });
            row.addView(thumb);
        }
        // genapkan baris terakhir agar lebar thumbnail seragam
        int rem = list.size() % 3;
        if (rem != 0 && row != null) {
            for (int i = rem; i < 3; i++) {
                View sp = new View(this);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(118), 1f);
                slp.setMargins(dp(4), dp(4), dp(4), dp(4));
                sp.setLayoutParams(slp);
                row.addView(sp);
            }
        }
        root.addView(sv);
        TextView note = new TextView(this);
        note.setText(tr("Ketuk foto untuk memakainya. Tekan lama untuk menghapus."));
        note.setTextSize(12);
        note.setTextColor(HOME_MUTED);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(10), 0, 0);
        root.addView(note);
        setContentView(root);
    }

    // ================= FOTO REFERENSI =================
    private File lastFile() { return new File(getFilesDir(), "last.jpg"); }

    private void pickFromGallery() {
        // Langsung tampilkan isi galeri, bukan pemilih aplikasi File/ZArchiver
        // (ACTION_OPEN_DOCUMENT memunculkan chooser itu di ColorOS).
        // Android 13+: photo picker sistem. Di bawahnya: ACTION_PICK ke
        // MediaStore gambar agar aplikasi Galeri yang terbuka.
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Intent i = new Intent(MediaStore.ACTION_PICK_IMAGES);
                i.setType("image/*");
                startActivityForResult(i, REQ_GALLERY);
                return;
            } catch (Exception e) {
                // photo picker tidak tersedia, lanjut ke cara berikutnya
            }
        }
        try {
            Intent i = new Intent(Intent.ACTION_PICK);
            i.setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*");
            startActivityForResult(i, REQ_GALLERY);
            return;
        } catch (Exception e) {
            // tidak ada aplikasi galeri yang menangani, lanjut ke fallback
        }
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_GALLERY);
        } catch (Exception e) {
            toast(tr("Tidak ada aplikasi pemilih foto di ponsel ini."));
        }
    }

    private void takePhoto() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingMode = 0;
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
            return;
        }
        launchCapture();
    }

    private void launchCapture() {
        try {
            captureFile = new File(getFilesDir(), "capture.jpg");
            if (captureFile.exists()) captureFile.delete();
            getSharedPreferences("jiplak", MODE_PRIVATE).edit()
                    .putBoolean("capture_pending", true)
                    .putInt("selected_mode", selectedMode).apply();
            Uri uri = MyFileProvider.uriFor(this, captureFile);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_CAPTURE);
        } catch (Exception e) {
            toast("Kamera tidak bisa dibuka: " + e.getMessage());
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CAPTURE) {
            getSharedPreferences("jiplak", MODE_PRIVATE).edit()
                    .putBoolean("capture_pending", false).apply();
            if (captureFile == null) captureFile = new File(getFilesDir(), "capture.jpg");
            if (captureFile.exists() && captureFile.length() > 0) {
                if (!finishCapture()) toast("Gagal memuat foto hasil jepretan.");
            }
            return;
        }
        if (res != RESULT_OK) return;
        try {
            if (req == REQ_GALLERY && data != null && data.getData() != null) {
                InputStream in = getContentResolver().openInputStream(data.getData());
                saveRefFromStream(in);
                refFromSaved = false;
                refAlreadySaved = false;
                if (in != null) in.close();
                if (pickingFromTrace) { pickingFromTrace = false; enterTrace(traceMode == 0 ? selectedMode : traceMode); }
                else showModePicker();
            }
        } catch (Exception e) {
            toast("Gagal memuat foto: " + e.getMessage());
        }
    }

    private void saveRefFromStream(InputStream in) throws Exception {
        File tmp = new File(getFilesDir(), "tmp.jpg");
        OutputStream out = new FileOutputStream(tmp);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.close();
        Bitmap bm = decodeDownsampled(tmp.getAbsolutePath());
        if (bm == null) throw new Exception("format foto tidak dikenali");
        saveBitmapJpg(bm, lastFile());
        bm.recycle();
        tmp.delete();
        loadRef(lastFile());
    }

    private void loadRef(File f) {
        if (refBitmap != null) { refBitmap.recycle(); refBitmap = null; }
        if (outlineBitmap != null) { outlineBitmap.recycle(); outlineBitmap = null; }
        refBitmap = decodeDownsampled(f.getAbsolutePath());
        overlayFitted = false;
    }

    private Bitmap decodeDownsampled(String path) { return decodeDownsampled(path, MAX_SIDE); }

    private Bitmap decodeDownsampled(String path, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0) return null;
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > maxSide) sample *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample;
        Bitmap bm = BitmapFactory.decodeFile(path, o);
        if (bm == null) return null;
        int w = bm.getWidth(), h = bm.getHeight();
        int longest = Math.max(w, h);
        if (longest > maxSide) {
            float s = (float) maxSide / longest;
            Bitmap scaled = Bitmap.createScaledBitmap(bm, Math.round(w * s), Math.round(h * s), true);
            bm.recycle();
            return scaled;
        }
        return bm;
    }

    private void saveBitmapJpg(Bitmap bm, File f) throws Exception {
        FileOutputStream out = new FileOutputStream(f);
        bm.compress(Bitmap.CompressFormat.JPEG, 90, out);
        out.close();
    }

    // ================= LAYAR LACAK =================
    private void enterTrace(int mode) {
        if (refBitmap == null) { toast("Pilih foto dulu."); showHome(); return; }
        traceMode = mode;
        selectedMode = mode;
        if (mode == MODE_CAMERA) {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                pendingMode = MODE_CAMERA;
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
                return;
            }
        }
        buildTraceView();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == REQ_CAMERA_PERM) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingMode == MODE_CAMERA) enterTrace(MODE_CAMERA);
                else if (pendingMode == 0) launchCapture();
            } else {
                toast("Izin kamera ditolak, jadi mode kamera tidak bisa dipakai.");
                showHome();
            }
        } else if (req == REQ_STORAGE) {
            int action = pendingSaveAction;
            pendingSaveAction = 0;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                if (action == SAVE_PHOTO) saveCameraPhoto();
                else if (action == SAVE_VIDEO) startRecording();
            } else {
                toast("Izin penyimpanan ditolak, foto/video tidak bisa disimpan ke galeri.");
            }
        }
    }

    // Android 10+ menyimpan ke galeri lewat MediaStore tanpa izin;
    // Android 9 ke bawah butuh WRITE_EXTERNAL_STORAGE.
    private boolean ensureStoragePermission(int action) {
        if (Build.VERSION.SDK_INT >= 29) return true;
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) return true;
        pendingSaveAction = action;
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
        return false;
    }

    private void buildTraceView() {
        currentScreen = "trace";
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final int modeAtBuild = traceMode;
        sliderKind = SLIDER_NONE;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        textureView = new TextureView(this);
        textureView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        textureView.setVisibility(modeAtBuild == MODE_CAMERA ? View.VISIBLE : View.GONE);
        root.addView(textureView);

        View darkBg = new View(this);
        screenBg = darkBg;
        darkBg.setBackgroundColor(outlineOn ? Color.WHITE : Color.parseColor("#111111"));
        darkBg.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        darkBg.setVisibility(modeAtBuild == MODE_SCREEN ? View.VISIBLE : View.GONE);
        root.addView(darkBg);

        overlay = new ImageView(this);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setScaleType(ImageView.ScaleType.MATRIX);
        overlay.setImageBitmap(currentBitmap());
        overlay.setAlpha(modeAtBuild == MODE_SCREEN ? 1f : overlayAlpha);
        overlay.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) { return handleOverlayTouch(e); }
        });
        root.addView(overlay);

        // --- bar atas: kembali (kiri), ganti kamera (kanan, mode kamera) ---
        LinearLayout top = new LinearLayout(this);
        topBar = top;
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topLp.gravity = Gravity.TOP;
        top.setLayoutParams(topLp);
        top.setPadding(dp(12), dp(12), dp(12), dp(8));

        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(Color.WHITE);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(0xCC222222);
        back.setBackground(backBg);
        back.setPadding(dp(11), dp(11), dp(11), dp(11));
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { backFromTrace(); }
        });
        top.addView(back);

        root.addView(top);

        // --- wadah bawah: baris tombol melayang + panel alat putih ---
        LinearLayout bottom = new LinearLayout(this);
        bottomContainer = bottom;
        bottom.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        bottom.setLayoutParams(bottomLp);

        LinearLayout floatRow = new LinearLayout(this);
        floatRowView = floatRow;
        floatRow.setOrientation(LinearLayout.HORIZONTAL);
        floatRow.setGravity(Gravity.CENTER_VERTICAL);
        floatRow.setPadding(dp(12), 0, dp(12), dp(10));

        ImageView lockBtn = floatingBtn(R.drawable.ic_lock, 0xB3FFFFFF, COLOR_DARK,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { setLocked(true); }
                });
        lockFloatBtn = lockBtn;
        floatRow.addView(lockBtn);

        View fSpacer = new View(this);
        fSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        floatRow.addView(fSpacer);

        if (modeAtBuild == MODE_CAMERA) {
            ImageView switchBtn = floatingBtn(R.drawable.ic_switch_camera, 0xB3FFFFFF, COLOR_DARK,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { switchCamera(); }
                    });
            floatRow.addView(switchBtn);
            flashBtn = floatingBtn(torchOn ? R.drawable.ic_flash : R.drawable.ic_flash_off,
                    0xB3FFFFFF, COLOR_DARK, new View.OnClickListener() {
                        @Override public void onClick(View v) { toggleTorch(); }
                    });
            floatRow.addView(flashBtn);
            ImageView photoBtn = floatingBtn(R.drawable.ic_camera, 0xB3FFFFFF, COLOR_DARK,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { saveCameraPhoto(); }
                    });
            floatRow.addView(photoBtn);
            videoBtn = floatingBtn(R.drawable.ic_video, recording ? 0xFFFF3B30 : 0xB3FFFFFF,
                    recording ? Color.WHITE : COLOR_DARK, new View.OnClickListener() {
                        @Override public void onClick(View v) { toggleRecording(); }
                    });
            floatRow.addView(videoBtn);
        } else {
            flashBtn = null;
            videoBtn = null;
        }
        bottom.addView(floatRow);

        // panel alat putih, sudut atas membulat
        LinearLayout panel = new LinearLayout(this);
        toolPanel = panel;
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(Color.WHITE);
        float r = dp(24);
        panelBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(panelBg);
        panel.setPadding(dp(8), dp(6), dp(8), dp(10));

        // baris slider (muncul saat alat slider diketuk / outline aktif)
        sliderRow = new LinearLayout(this);
        sliderRow.setOrientation(LinearLayout.HORIZONTAL);
        sliderRow.setGravity(Gravity.CENTER_VERTICAL);
        sliderRow.setPadding(dp(12), dp(4), dp(12), dp(2));
        sliderRow.setVisibility(View.GONE);
        sliderLabel = new TextView(this);
        sliderLabel.setTextSize(12);
        sliderLabel.setTextColor(COLOR_DARK);
        sliderLabel.setLayoutParams(new LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT));
        sliderRow.addView(sliderLabel);
        sliderBar = new SeekBar(this);
        sliderBar.setMax(100);
        sliderBar.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sliderBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                if (sliderKind == SLIDER_DARKNESS) {
                    overlayAlpha = Math.max(0.1f, p / 100f);
                    if (overlay != null) overlay.setAlpha(overlayAlpha);
                } else if (sliderKind == SLIDER_BRIGHTNESS) {
                    screenBrightness = Math.max(0.1f, p / 100f);
                    applyBrightness(screenBrightness);
                } else if (sliderKind == SLIDER_OUTLINE) {
                    outlineStrength = p;
                } else if (sliderKind == SLIDER_ZOOM) {
                    float cap = Math.max(1f, Math.min(maxZoom, 6f));
                    camZoom = 1f + (cap - 1f) * p / 100f;
                    sliderLabel.setText(String.format(Locale.US, "Zoom %.1f×", camZoom).replace('.', ','));
                    applyPreviewSettings();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                if (sliderKind == SLIDER_OUTLINE && outlineOn) regenerateOutline();
            }
        });
        sliderRow.addView(sliderBar);
        panel.addView(sliderRow);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        if (modeAtBuild == MODE_CAMERA) {
            darknessTool = toolItem(R.drawable.ic_darkness, "Transparansi", new View.OnClickListener() {
                @Override public void onClick(View v) { toggleSlider(SLIDER_DARKNESS); }
            });
        } else {
            darknessTool = toolItem(R.drawable.ic_brightness, "Kecerahan", new View.OnClickListener() {
                @Override public void onClick(View v) { toggleSlider(SLIDER_BRIGHTNESS); }
            });
        }
        row.addView(darknessTool);

        row.addView(toolItem(R.drawable.ic_mirror, "Cermin", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (overlay == null) return;
                overlayMatrix.postScale(-1, 1, overlay.getWidth() / 2f, overlay.getHeight() / 2f);
                overlay.setImageMatrix(overlayMatrix);
            }
        }));

        outlineTool = toolItem(R.drawable.ic_outline, "Outline", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleOutline(); }
        });
        setToolActive(outlineTool, outlineOn);
        row.addView(outlineTool);

        if (modeAtBuild == MODE_CAMERA) {
            row.addView(toolItem(R.drawable.ic_zoom, "Perbesar", new View.OnClickListener() {
                @Override public void onClick(View v) { toggleSlider(SLIDER_ZOOM); }
            }));
        }

        row.addView(toolItem(R.drawable.ic_rotate, "Putar 90°", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (overlay == null) return;
                overlayMatrix.postRotate(90, overlay.getWidth() / 2f, overlay.getHeight() / 2f);
                overlay.setImageMatrix(overlayMatrix);
            }
        }));

        row.addView(toolItem(R.drawable.ic_photo, "Ganti Foto", new View.OnClickListener() {
            @Override public void onClick(View v) { pickingFromTrace = true; pickFromGallery(); }
        }));

        View saveTool = toolItem(R.drawable.ic_save, "Simpan", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (refFromSaved) toast("Foto ini dari Tersimpan, jadi tidak perlu disimpan lagi.");
                else if (!refAlreadySaved) saveReference();
            }
        });
        saveToolView = saveTool;
        updateSaveTool();
        row.addView(saveTool);

        row.addView(toolItem(R.drawable.ic_reset, "Reset", new View.OnClickListener() {
            @Override public void onClick(View v) { fitOverlay(); }
        }));

        hsv.addView(row);
        panel.addView(hsv);
        bottom.addView(panel);
        root.addView(bottom);

        // tombol buka kunci: ikon gembok terbuka melayang seperti tombol utama lain
        ImageView unlockBtn = floatingBtn(R.drawable.ic_unlock, 0xB3FFFFFF, COLOR_DARK,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { setLocked(false); }
                });
        FrameLayout.LayoutParams unlockLp = new FrameLayout.LayoutParams(dp(50), dp(50));
        unlockLp.gravity = Gravity.BOTTOM | Gravity.START;
        unlockLp.setMargins(dp(16), 0, 0, dp(10));
        unlockBtn.setLayoutParams(unlockLp);
        unlockBtn.setVisibility(View.GONE);
        unlockPill = unlockBtn;
        root.addView(unlockBtn);

        if (modeAtBuild == MODE_SCREEN) applyBrightness(screenBrightness);
        else applyBrightness(-1f);
        setLocked(overlayLocked);
        setContentView(root);
        animateIn(bottom, 30, 60);
        animateIn(top, -14, 0);
        overlay.post(new Runnable() {
            @Override public void run() { fitOverlay(); }
        });
        if (modeAtBuild == MODE_CAMERA) {
            textureView.setSurfaceTextureListener(surfaceListener);
            if (textureView.isAvailable()) openCamera();
        }
        maybeShowTutorial(root, modeAtBuild);
    }

    // Slider dinamis: ketuk alat untuk tampil/sembunyi.
    private void toggleSlider(int kind) {
        if (sliderKind == kind) {
            sliderKind = SLIDER_NONE;
            sliderRow.setVisibility(View.GONE);
            setToolActive(darknessTool, false);
            return;
        }
        showSlider(kind);
    }

    private void showSlider(int kind) {
        sliderKind = kind;
        if (kind == SLIDER_DARKNESS) {
            sliderLabel.setText(tr("Transparansi"));
            sliderBar.setProgress(Math.round(overlayAlpha * 100));
            setToolActive(darknessTool, true);
        } else if (kind == SLIDER_BRIGHTNESS) {
            sliderLabel.setText(tr("Kecerahan"));
            sliderBar.setProgress(Math.round(screenBrightness * 100));
            setToolActive(darknessTool, true);
        } else if (kind == SLIDER_ZOOM) {
            float cap = Math.max(1f, Math.min(maxZoom, 6f));
            sliderLabel.setText(String.format(Locale.US, "Zoom %.1f×", camZoom).replace('.', ','));
            sliderBar.setProgress(cap <= 1f ? 0 : Math.round((camZoom - 1f) / (cap - 1f) * 100));
            setToolActive(darknessTool, false);
        } else if (kind == SLIDER_OUTLINE) {
            sliderLabel.setText(tr("Kekuatan Garis"));
            sliderBar.setProgress(outlineStrength);
            setToolActive(darknessTool, false);
        }
        sliderRow.setVisibility(View.VISIBLE);
    }

    private void toggleOutline() {
        outlineOn = !outlineOn;
        if (outlineBitmap != null) { outlineBitmap.recycle(); outlineBitmap = null; }
        setToolActive(outlineTool, outlineOn);
        if (screenBg != null) screenBg.setBackgroundColor(
                outlineOn ? Color.WHITE : Color.parseColor("#111111"));
        if (overlay != null) { overlay.setImageBitmap(currentBitmap()); fitOverlay(); }
        if (outlineOn) {
            showSlider(SLIDER_OUTLINE);
            toast("Outline nyala: gambar jadi garis sketsa. Atur kekuatan garisnya bila perlu.");
        } else {
            if (sliderKind == SLIDER_OUTLINE) {
                sliderKind = SLIDER_NONE;
                sliderRow.setVisibility(View.GONE);
            }
            toast("Outline mati.");
        }
    }

    private void regenerateOutline() {
        if (outlineBitmap != null) { outlineBitmap.recycle(); outlineBitmap = null; }
        if (overlay != null) overlay.setImageBitmap(currentBitmap());
    }

    // Hash isi gambar ternormalisasi: kecilkan ke 96x96 dan kuantisasi warna,
    // supaya foto yang sama tetap terdeteksi walau sudah lewat kompresi JPEG.
    private String bitmapHash(Bitmap bm) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bm, 96, 96, true);
            int[] px = new int[96 * 96];
            small.getPixels(px, 0, 96, 0, 0, 96, 96);
            if (small != bm) small.recycle();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((byte) (bm.getWidth() >> 8));
            md.update((byte) bm.getWidth());
            md.update((byte) (bm.getHeight() >> 8));
            md.update((byte) bm.getHeight());
            byte[] buf = new byte[px.length * 3];
            for (int i = 0; i < px.length; i++) {
                int c = px[i];
                buf[i * 3] = (byte) (Color.red(c) >> 4);
                buf[i * 3 + 1] = (byte) (Color.green(c) >> 4);
                buf[i * 3 + 2] = (byte) (Color.blue(c) >> 4);
            }
            byte[] digest = md.digest(buf);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private String savedFileHash(File f) {
        Bitmap bm = decodeDownsampled(f.getAbsolutePath(), 512);
        if (bm == null) return null;
        String h = bitmapHash(bm);
        bm.recycle();
        return h;
    }

    // Bersihkan duplikat lama di koleksi Tersimpan, sisakan yang terbaru.
    private void dedupeSaved() {
        File[] files = savedDir().listFiles();
        if (files == null) return;
        java.util.List<File> list = new ArrayList<File>();
        for (File f : files) if (f.isFile() && f.getName().endsWith(".jpg")) list.add(f);
        Collections.sort(list, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        Set<String> seen = new HashSet<String>();
        for (File f : list) {
            String h = savedFileHash(f);
            if (h == null) continue;
            if (seen.contains(h)) f.delete();
            else seen.add(h);
        }
    }

    // Simpan foto referensi saat ini ke koleksi Tersimpan (files/saved/),
    // tanpa duplikat: foto yang sama tidak disimpan dua kali.
    // Alat Simpan redup + mati bila foto berasal dari Tersimpan atau
    // sudah berhasil disimpan; hidup lagi begitu foto referensi berganti.
    private void updateSaveTool() {
        if (saveToolView == null) return;
        boolean off = refFromSaved || refAlreadySaved;
        saveToolView.setAlpha(off ? 0.35f : 1f);
        saveToolView.setEnabled(!off);
    }

    private void saveReference() {
        if (refFromSaved) { toast("Foto ini dari Tersimpan, jadi tidak perlu disimpan lagi."); return; }
        if (refAlreadySaved) return;
        if (refBitmap == null) { toast("Belum ada foto referensi."); return; }
        try {
            String hash = bitmapHash(refBitmap);
            if (hash != null) {
                File[] files = savedDir().listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && f.getName().endsWith(".jpg")
                                && hash.equals(savedFileHash(f))) {
                            refAlreadySaved = true;
                            updateSaveTool();
                            toast("Foto ini sudah ada di Tersimpan.");
                            return;
                        }
                    }
                }
            }
            String name = "ref-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(new Date()) + ".jpg";
            saveBitmapJpg(refBitmap, new File(savedDir(), name));
            refAlreadySaved = true;
            updateSaveTool();
            toast("Foto referensi tersimpan. Lihat di Tersimpan.");
        } catch (Exception e) {
            toast("Gagal menyimpan: " + e.getMessage());
        }
    }

    // Popup tutorial singkat, sekali per mode.
    private void maybeShowTutorial(final FrameLayout root, final int mode) {
        SharedPreferences prefs = getSharedPreferences("jiplak", MODE_PRIVATE);
        final String key = mode == MODE_CAMERA ? "tutorial_camera_shown" : "tutorial_screen_shown";
        if (prefs.getBoolean(key, false)) return;

        final FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0x99000000);
        dim.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(roundedBg(Color.WHITE, 24));
        card.setPadding(dp(24), dp(20), dp(24), dp(24));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER;
        cardLp.setMargins(dp(28), 0, dp(28), 0);
        card.setLayoutParams(cardLp);

        ImageView illo = new ImageView(this);
        illo.setImageResource(R.drawable.ic_tutorial);
        illo.setAdjustViewBounds(true);
        illo.setLayoutParams(new LinearLayout.LayoutParams(dp(220), dp(176)));
        card.addView(illo);

        TextView text = new TextView(this);
        text.setText(tr(mode == MODE_CAMERA
                ? "Letakkan ponsel di atas kaca atau tripod, lalu telusuri garis yang terlihat di kertas."
                : "Letakkan kertas di atas layar, lalu jiplak gambarnya. Atur kecerahan agar garis terlihat jelas."));
        text.setTextSize(15);
        text.setTextColor(0xFF333333);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, dp(16), 0, dp(20));
        card.addView(text);

        Button ok = new Button(this);
        ok.setText(tr("Mengerti"));
        ok.setTextSize(15);
        ok.setAllCaps(false);
        ok.setTextColor(Color.WHITE);
        ok.setBackground(roundedBg(COLOR_ACCENT, 24));
        ok.setPadding(dp(36), dp(12), dp(36), dp(12));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                getSharedPreferences("jiplak", MODE_PRIVATE).edit().putBoolean(key, true).apply();
                root.removeView(dim);
            }
        });
        card.addView(ok);
        dim.addView(card);
        root.addView(dim);
        dim.setAlpha(0f);
        dim.animate().alpha(1f).setDuration(260)
                .setInterpolator(new DecelerateInterpolator()).start();
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.animate().scaleX(1f).scaleY(1f).setDuration(320)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private Bitmap currentBitmap() {
        if (!outlineOn) return refBitmap;
        if (outlineBitmap == null && refBitmap != null) outlineBitmap = makeOutline(refBitmap);
        return outlineBitmap != null ? outlineBitmap : refBitmap;
    }

    // Outline/sketsa: deteksi tepi Sobel -> garis hitam tipis dan detail.
    // Kekuatan garis (0..100): 50 = ambang 18, gain 3.0 (menyesuaikan aplikasi asli).
    // Mode kamera: latar transparan (kertas terlihat). Mode layar: latar putih.
    private Bitmap makeOutline(Bitmap src) {
        int maxSide = 1024;
        Bitmap small = src;
        int longest = Math.max(src.getWidth(), src.getHeight());
        if (longest > maxSide) {
            float sc = (float) maxSide / longest;
            small = Bitmap.createScaledBitmap(src,
                    Math.max(1, Math.round(src.getWidth() * sc)),
                    Math.max(1, Math.round(src.getHeight() * sc)), true);
        }
        int w = small.getWidth(), h = small.getHeight();
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        float[] gray = new float[w * h];
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            gray[i] = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c);
        }
        // blur kotak 3x3 satu kali supaya garis tidak berisik
        float[] blur = new float[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float sum = 0; int n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    int yy = y + dy; if (yy < 0 || yy >= h) continue;
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx; if (xx < 0 || xx >= w) continue;
                        sum += gray[yy * w + xx]; n++;
                    }
                }
                blur[y * w + x] = sum / n;
            }
        }
        float threshold = 38f - outlineStrength * 0.4f; // 50 -> 18
        float gain = 1.5f + outlineStrength * 0.03f;    // 50 -> 3.0
        boolean whiteBg = traceMode == MODE_SCREEN;
        int[] out = new int[w * h];
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                float gx = -blur[i - w - 1] - 2 * blur[i - 1] - blur[i + w - 1]
                         + blur[i - w + 1] + 2 * blur[i + 1] + blur[i + w + 1];
                float gy = -blur[i - w - 1] - 2 * blur[i - w] - blur[i - w + 1]
                         + blur[i + w - 1] + 2 * blur[i + w] + blur[i + w + 1];
                float mag = (float) Math.sqrt(gx * gx + gy * gy);
                int a = Math.round((mag - threshold) * gain);
                if (a < 0) a = 0; if (a > 255) a = 255;
                out[i] = whiteBg ? Color.argb(255, 255 - a, 255 - a, 255 - a)
                                 : Color.argb(a, 0, 0, 0);
            }
        }
        if (whiteBg) {
            for (int x = 0; x < w; x++) { out[x] = Color.WHITE; out[(h - 1) * w + x] = Color.WHITE; }
            for (int y = 0; y < h; y++) { out[y * w] = Color.WHITE; out[y * w + w - 1] = Color.WHITE; }
        }
        if (small != src) small.recycle();
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    private void fitOverlay() {
        Bitmap cur = currentBitmap();
        if (overlay == null || cur == null || overlay.getWidth() == 0) return;
        RectF src = new RectF(0, 0, cur.getWidth(), cur.getHeight());
        RectF dst = new RectF(0, 0, overlay.getWidth(), overlay.getHeight());
        overlayMatrix.setRectToRect(src, dst, Matrix.ScaleToFit.CENTER);
        overlay.setImageMatrix(overlayMatrix);
        overlayFitted = true;
    }

    // Kunci = bar atas + panel alat hilang, tampilan bersih dan luas; tombol
    // ikon gembok terbuka di pojok kiri bawah. Tombol utama (Ganti Kamera, Senter, Foto, Rekam)
    // tetap tampil dan bisa dipakai. Overlay tidak bisa digeser/di-zoom.
    private void setLocked(boolean locked) {
        overlayLocked = locked;
        if (topBar != null) topBar.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (toolPanel != null) toolPanel.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (lockFloatBtn != null) lockFloatBtn.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (unlockPill != null) unlockPill.setVisibility(locked ? View.VISIBLE : View.GONE);
        if (locked) toast("Terkunci. Tombol utama tetap bisa dipakai; ketuk ikon gembok terbuka untuk membuka.");
    }

    private void applyBrightness(float value) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = value; // -1 = ikut sistem, 0.01..1 = manual
        getWindow().setAttributes(lp);
    }

    // ---- gestur overlay: geser 1 jari, pinch zoom, putar 2 jari ----
    private boolean handleOverlayTouch(MotionEvent e) {
        if (overlayLocked || overlay == null) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                savedMatrix.set(overlayMatrix);
                startPt.set(e.getX(), e.getY());
                gestMode = GEST_DRAG;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    oldDist = spacing(e);
                    oldRot = rotation(e);
                    if (oldDist > 10f) {
                        savedMatrix.set(overlayMatrix);
                        midPoint(midPt, e);
                        gestMode = GEST_PINCH;
                    }
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (gestMode == GEST_DRAG) {
                    overlayMatrix.set(savedMatrix);
                    overlayMatrix.postTranslate(e.getX() - startPt.x, e.getY() - startPt.y);
                    overlay.setImageMatrix(overlayMatrix);
                } else if (gestMode == GEST_PINCH && e.getPointerCount() == 2) {
                    float d = spacing(e);
                    float r = rotation(e);
                    if (d > 10f) {
                        overlayMatrix.set(savedMatrix);
                        overlayMatrix.postScale(d / oldDist, d / oldDist, midPt.x, midPt.y);
                        overlayMatrix.postRotate(r - oldRot, midPt.x, midPt.y);
                        overlay.setImageMatrix(overlayMatrix);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                gestMode = GEST_NONE;
                break;
        }
        return true;
    }

    private float spacing(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
    private float rotation(MotionEvent e) {
        double d = Math.toDegrees(Math.atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)));
        return (float) d;
    }
    private void midPoint(PointF p, MotionEvent e) {
        p.set((e.getX(0) + e.getX(1)) / 2f, (e.getY(0) + e.getY(1)) / 2f);
    }

    // ================= KAMERA (Camera2) =================
    private final TextureView.SurfaceTextureListener surfaceListener = new TextureView.SurfaceTextureListener() {
        @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { openCamera(); }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { configureTransform(w, h); }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
        @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
    };

    private void startBg() {
        bgThread = new HandlerThread("cam-bg");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());
    }
    private void stopBg() {
        if (bgThread != null) { bgThread.quitSafely(); bgThread = null; bgHandler = null; }
    }

    private void openCamera() {
        if (textureView == null || !textureView.isAvailable()) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        camManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            camId = null;
            for (String id : camManager.getCameraIdList()) {
                CameraCharacteristics c = camManager.getCameraCharacteristics(id);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == lensFacing) { camId = id; break; }
            }
            if (camId == null) {
                String[] ids = camManager.getCameraIdList();
                if (ids.length == 0) { toast("Tidak ada kamera di ponsel ini."); return; }
                camId = ids[0];
                toast(lensFacing == CameraCharacteristics.LENS_FACING_FRONT
                        ? "Kamera depan tidak tersedia di ponsel ini."
                        : "Kamera belakang tidak tersedia di ponsel ini.");
            }
            CameraCharacteristics c = camManager.getCameraCharacteristics(camId);
            Integer so = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = so == null ? 0 : so;
            Boolean fl = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            flashAvailable = fl != null && fl;
            if (flashBtn != null) {
                boolean canTorch = flashAvailable
                        && lensFacing == CameraCharacteristics.LENS_FACING_BACK;
                flashBtn.setAlpha(canTorch ? 1f : 0.35f);
            }
            Float mz = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            maxZoom = mz == null ? 1f : mz;
            activeArray = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (bgThread == null) startBg();
            camManager.openCamera(camId, deviceCallback, bgHandler);
        } catch (Exception e) {
            toast("Kamera gagal dibuka: " + e.getMessage());
        }
    }

    private final CameraDevice.StateCallback deviceCallback = new CameraDevice.StateCallback() {
        @Override public void onOpened(CameraDevice d) {
            camDevice = d;
            createPreviewSession();
        }
        @Override public void onDisconnected(CameraDevice d) { closeCamera(); }
        @Override public void onError(CameraDevice d, int err) { closeCamera(); }
    };

    private void createPreviewSession() {
        if (camDevice == null || textureView == null) return;
        try {
            SurfaceTexture st = textureView.getSurfaceTexture();
            previewSize = choosePreviewSize();
            st.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            Surface surface = new Surface(st);
            previewBuilder = camDevice.createCaptureRequest(
                    recordSurface != null ? CameraDevice.TEMPLATE_RECORD
                                          : CameraDevice.TEMPLATE_PREVIEW);
            previewBuilder.addTarget(surface);
            java.util.List<Surface> targets = new ArrayList<Surface>();
            targets.add(surface);
            if (recordSurface != null) {
                previewBuilder.addTarget(recordSurface);
                targets.add(recordSurface);
            }
            previewBuilder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            camDevice.createCaptureSession(targets,
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession s) {
                            camSession = s;
                            try {
                                applyPreviewSettings();
                                s.setRepeatingRequest(previewBuilder.build(), null, bgHandler);
                                if (recordStarting && recorder != null) {
                                    recorder.start();
                                    recording = true;
                                    recordStarting = false;
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            updateVideoBtn();
                                            toast("Merekam progres… ketuk tombol video lagi untuk berhenti.");
                                        }
                                    });
                                }
                            } catch (Exception e) {
                                recordStarting = false;
                                toast("Preview gagal: " + e.getMessage());
                            }
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession s) {
                            toast("Preview kamera gagal dikonfigurasi.");
                        }
                    }, bgHandler);
            configureTransform(textureView.getWidth(), textureView.getHeight());
        } catch (Exception e) {
            toast("Kamera gagal: " + e.getMessage());
        }
    }

    // Pilih ukuran preview yang rasio tampilnya paling dekat dengan rasio
    // TextureView, supaya crop-nya minimal dan gambar tidak gepeng.
    private Size choosePreviewSize() {
        try {
            CameraCharacteristics c = camManager.getCameraCharacteristics(camId);
            StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map.getOutputSizes(SurfaceTexture.class);
            int vw = textureView != null ? textureView.getWidth() : 0;
            int vh = textureView != null ? textureView.getHeight() : 0;
            if (vw <= 0 || vh <= 0) { vw = 720; vh = 1280; }
            final float viewRatio = (float) vw / vh;
            final boolean rotated = sensorOrientation == 90 || sensorOrientation == 270;
            Size best = null;
            double bestScore = Double.MAX_VALUE;
            for (Size sz : sizes) {
                if (sz.getWidth() > 1920 || sz.getHeight() > 1920) continue;
                float dispRatio = rotated
                        ? (float) sz.getHeight() / sz.getWidth()
                        : (float) sz.getWidth() / sz.getHeight();
                double score = Math.abs(Math.log(dispRatio / viewRatio));
                // seri: pilih resolusi lebih besar (tetap dibatasi di atas)
                if (score < bestScore - 0.001
                        || (Math.abs(score - bestScore) <= 0.001 && best != null
                            && sz.getWidth() * sz.getHeight() > best.getWidth() * best.getHeight())) {
                    bestScore = score;
                    best = sz;
                }
            }
            return best != null ? best : sizes[0];
        } catch (Exception e) { return new Size(1280, 720); }
    }

    // Center-crop seragam: buffer diskalakan sama besar di kedua sumbu lalu
    // kelebihan sisinya terpotong, jadi preview tidak pernah tertarik/gepeng.
    private void configureTransform(int vw, int vh) {
        if (textureView == null || vw == 0 || vh == 0 || previewSize == null) return;
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        boolean rotated = sensorOrientation == 90 || sensorOrientation == 270;
        float dispW = rotated ? previewSize.getHeight() : previewSize.getWidth();
        float dispH = rotated ? previewSize.getWidth() : previewSize.getHeight();
        if (rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270) {
            float tmp = dispW; dispW = dispH; dispH = tmp;
        }
        float viewRatio = (float) vw / vh;
        float bufRatio = dispW / dispH;
        float scale = Math.max(bufRatio / viewRatio, viewRatio / bufRatio);
        Matrix m = new Matrix();
        m.postScale(scale, scale, vw / 2f, vh / 2f);
        if (rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270) {
            m.postRotate(90 * (rot - 2), vw / 2f, vh / 2f);
        } else if (rot == Surface.ROTATION_180) {
            m.postRotate(180, vw / 2f, vh / 2f);
        }
        textureView.setTransform(m);
    }

    // Terapkan senter + zoom kamera (SCALER_CROP_REGION, kompatibel Android 9).
    private void applyPreviewSettings() {
        if (previewBuilder == null) return;
        boolean on = torchOn && flashAvailable && lensFacing == CameraCharacteristics.LENS_FACING_BACK;
        previewBuilder.set(CaptureRequest.FLASH_MODE,
                on ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        if (activeArray != null && camZoom > 1f) {
            int w = Math.round(activeArray.width() / camZoom);
            int h = Math.round(activeArray.height() / camZoom);
            int x = activeArray.left + (activeArray.width() - w) / 2;
            int y = activeArray.top + (activeArray.height() - h) / 2;
            previewBuilder.set(CaptureRequest.SCALER_CROP_REGION, new Rect(x, y, x + w, y + h));
        } else if (activeArray != null) {
            previewBuilder.set(CaptureRequest.SCALER_CROP_REGION, activeArray);
        }
        if (camSession != null) {
            try { camSession.setRepeatingRequest(previewBuilder.build(), null, bgHandler); } catch (Exception ignored) {}
        }
    }

    private void toggleTorch() {
        if (!flashAvailable || lensFacing != CameraCharacteristics.LENS_FACING_BACK) {
            toast("Senter tidak tersedia di kamera ini.");
            return;
        }
        torchOn = !torchOn;
        applyPreviewSettings();
        updateFlashBtn();
    }

    private void updateFlashBtn() {
        if (flashBtn == null) return;
        flashBtn.setImageResource(torchOn ? R.drawable.ic_flash : R.drawable.ic_flash_off);
        flashBtn.setColorFilter(torchOn ? COLOR_ACCENT : COLOR_DARK);
    }

    private void switchCamera() {
        int target = lensFacing == CameraCharacteristics.LENS_FACING_BACK
                ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        try {
            if (camManager == null) camManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            boolean exists = false;
            for (String id : camManager.getCameraIdList()) {
                Integer f = camManager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == target) { exists = true; break; }
            }
            if (!exists) {
                toast(target == CameraCharacteristics.LENS_FACING_FRONT
                        ? "Kamera depan tidak tersedia di ponsel ini."
                        : "Kamera belakang tidak tersedia di ponsel ini.");
                return;
            }
        } catch (Exception ignored) {}
        if (recording || recordStarting) stopRecording(false, false);
        lensFacing = target;
        torchOn = false;
        camZoom = 1f;
        updateFlashBtn();
        closeCamera();
        openCamera();
        toast(lensFacing == CameraCharacteristics.LENS_FACING_FRONT
                ? "Kamera depan." : "Kamera belakang.");
    }

    private void closeCamera() {
        try { if (camSession != null) { camSession.close(); camSession = null; } } catch (Exception ignored) {}
        try { if (camDevice != null) { camDevice.close(); camDevice = null; } } catch (Exception ignored) {}
        stopBg();
    }

    // ================= REKAM PROGRES (kamera saja, tanpa overlay) =================
    private void toggleRecording() {
        if (recording || recordStarting) {
            stopRecording(false);
            return;
        }
        if (!ensureStoragePermission(SAVE_VIDEO)) return;
        startRecording();
    }

    // Ukuran video: rasio tampil (memperhitungkan rotasi sensor) paling dekat
    // dengan rasio preview/layar, supaya hasil portrait full-frame, bukan kotak.
    private Size chooseVideoSize() {
        try {
            CameraCharacteristics c = camManager.getCameraCharacteristics(camId);
            StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map.getOutputSizes(MediaRecorder.class);
            int vw = textureView != null ? textureView.getWidth() : 0;
            int vh = textureView != null ? textureView.getHeight() : 0;
            if (vw <= 0 || vh <= 0) {
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                vw = dm.widthPixels; vh = dm.heightPixels;
            }
            final float viewRatio = (float) vw / vh;
            final boolean rotated = sensorOrientation == 90 || sensorOrientation == 270;
            Size best = null;
            double bestScore = Double.MAX_VALUE;
            for (Size sz : sizes) {
                int w = sz.getWidth(), h = sz.getHeight();
                if (w > 1280 || h > 1280) continue; // maks sisi 1280, ringan di HP 2 GB
                if (w % 2 != 0 || h % 2 != 0) continue;
                float dispRatio = rotated ? (float) h / w : (float) w / h;
                double score = Math.abs(Math.log(dispRatio / viewRatio));
                if (score < bestScore - 0.001
                        || (Math.abs(score - bestScore) <= 0.001 && best != null
                            && w * h > best.getWidth() * best.getHeight())) {
                    bestScore = score;
                    best = sz;
                }
            }
            if (best != null) return best;
            // fallback: ukuran terdekat yang tersedia apa pun
            if (sizes.length > 0) return sizes[sizes.length - 1];
        } catch (Exception ignored) {}
        return new Size(720, 1280);
    }

    private int videoOrientationHint() {
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        int degrees = rot == Surface.ROTATION_90 ? 90
                : rot == Surface.ROTATION_180 ? 180
                : rot == Surface.ROTATION_270 ? 270 : 0;
        if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            return (sensorOrientation + degrees) % 360;
        }
        return (sensorOrientation - degrees + 360) % 360;
    }

    private void startRecording() {
        if (camDevice == null || textureView == null || !textureView.isAvailable()) {
            toast("Kamera belum siap untuk merekam.");
            return;
        }
        try {
            Size vs = chooseVideoSize();
            String name = "jiplak-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                    .format(new Date()) + ".mp4";
            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(vs.getWidth(), vs.getHeight());
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(5000000);
            recorder.setOrientationHint(videoOrientationHint());
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/JiplakAR");
                v.put(MediaStore.Video.Media.IS_PENDING, 1);
                recordUri = getContentResolver().insert(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                if (recordUri == null) throw new Exception("MediaStore menolak");
                recordFd = getContentResolver().openFileDescriptor(recordUri, "w");
                recorder.setOutputFile(recordFd.getFileDescriptor());
                recordFile = null;
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_MOVIES), "JiplakAR");
                if (!dir.exists()) dir.mkdirs();
                recordFile = new File(dir, name);
                recorder.setOutputFile(recordFile.getAbsolutePath());
                recordUri = null;
            }
            recorder.prepare();
            recordSurface = recorder.getSurface();
            recordStarting = true;
            // buat ulang sesi: preview + surface perekam (overlay tidak ikut)
            try { if (camSession != null) { camSession.close(); camSession = null; } }
            catch (Exception ignored) {}
            createPreviewSession();
        } catch (Exception e) {
            toast("Rekam gagal: " + e.getMessage());
            cleanupRecorder();
            recordStarting = false;
            updateVideoBtn();
        }
    }

    private void cleanupRecorder() {
        try { if (recorder != null) { recorder.reset(); recorder.release(); } }
        catch (Exception ignored) {}
        recorder = null;
        recordSurface = null;
        try { if (recordFd != null) recordFd.close(); } catch (Exception ignored) {}
        recordFd = null;
    }

    // silent=true saat berhenti karena keluar mode/destroy.
    private void stopRecording(boolean silent) { stopRecording(silent, true); }

    // restartSession=false bila kamera memang akan ditutup/diganti.
    private void stopRecording(boolean silent, boolean restartSession) {
        boolean wasRecording = recording || recordStarting;
        recording = false;
        recordStarting = false;
        boolean stoppedOk = false;
        try {
            if (recorder != null && wasRecording) { recorder.stop(); stoppedOk = true; }
        } catch (Exception ignored) {}
        cleanupRecorder();
        updateVideoBtn();
        if (wasRecording) {
            if (stoppedOk) {
                if (recordUri != null && Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Video.Media.IS_PENDING, 0);
                    try { getContentResolver().update(recordUri, v, null, null); }
                    catch (Exception ignored) {}
                    toast("Video tersimpan di galeri (Movies/JiplakAR).");
                } else if (recordFile != null) {
                    scanGallery(recordFile, "video/mp4");
                    toast("Video tersimpan di galeri: " + recordFile.getAbsolutePath());
                }
            } else {
                // rekaman terlalu pendek/gagal: buang entri agar tidak jadi file rusak di galeri
                if (recordUri != null) {
                    try { getContentResolver().delete(recordUri, null, null); }
                    catch (Exception ignored) {}
                } else if (recordFile != null && recordFile.exists()) {
                    recordFile.delete();
                }
                if (!silent) toast("Rekaman terlalu pendek, tidak disimpan.");
            }
            recordUri = null;
            recordFile = null;
            // kembali ke sesi preview saja
            if (restartSession && camDevice != null && traceMode == MODE_CAMERA
                    && textureView != null && textureView.isAvailable()) {
                try { if (camSession != null) { camSession.close(); camSession = null; } }
                catch (Exception ignored) {}
                createPreviewSession();
            }
        }
    }

    private void updateVideoBtn() {
        if (videoBtn == null) return;
        boolean active = recording || recordStarting;
        videoBtn.setBackground(roundedBg(active ? 0xFFFF3B30 : 0xB3FFFFFF, 14));
        videoBtn.setColorFilter(active ? Color.WHITE : COLOR_DARK);
    }

    private void scanGallery(File f, String mime) {
        MediaScannerConnection.scanFile(this, new String[]{f.getAbsolutePath()},
                new String[]{mime}, null);
    }

    // ================= FOTO KAMERA MURNI (tanpa overlay) =================
    private void saveCameraPhoto() {
        if (textureView == null || !textureView.isAvailable()) {
            toast("Kamera belum siap.");
            return;
        }
        if (!ensureStoragePermission(SAVE_PHOTO)) return;
        Bitmap frame = textureView.getBitmap(); // frame kamera saja, overlay tidak ikut
        if (frame == null) { toast("Gagal mengambil foto."); return; }
        String name = "jiplak-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                .format(new Date()) + ".jpg";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/JiplakAR");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new Exception("MediaStore menolak");
                OutputStream out = getContentResolver().openOutputStream(uri);
                frame.compress(Bitmap.CompressFormat.JPEG, 92, out);
                out.close();
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
                toast("Foto tersimpan di galeri (Pictures/JiplakAR).");
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES), "JiplakAR");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                FileOutputStream out = new FileOutputStream(f);
                frame.compress(Bitmap.CompressFormat.JPEG, 92, out);
                out.close();
                scanGallery(f, "image/jpeg");
                toast("Foto tersimpan di galeri: " + f.getAbsolutePath());
            }
        } catch (Exception e) {
            toast("Gagal menyimpan foto: " + e.getMessage());
        } finally {
            frame.recycle();
        }
    }

    // Kembali dari layar lacak: hentikan rekaman dengan rapi, lalu ke pilihan mode.
    private void backFromTrace() {
        if (recording || recordStarting) stopRecording(false, false);
        showModePicker();
    }

    @Override public void onBackPressed() {
        if ("trace".equals(currentScreen)) {
            if (overlayLocked) { setLocked(false); return; }
            backFromTrace();
        } else if ("mode".equals(currentScreen) || "saved".equals(currentScreen)) {
            showHome();
        } else {
            super.onBackPressed();
        }
    }

    // ================= LIFECYCLE =================
    @Override protected void onResume() {
        super.onResume();
        if (traceMode == MODE_CAMERA && textureView != null && textureView.isAvailable()) openCamera();
    }
    @Override protected void onPause() {
        if (recording || recordStarting) stopRecording(true, false);
        closeCamera();
        super.onPause();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (textureView != null) configureTransform(textureView.getWidth(), textureView.getHeight());
    }
    @Override protected void onDestroy() {
        stopRecording(true, false);
        closeCamera();
        if (refBitmap != null) refBitmap.recycle();
        if (outlineBitmap != null) outlineBitmap.recycle();
        super.onDestroy();
    }

    private String tr(String key) { return Lang.tr(lang, key); }

    /** Animasi masuk standar Android: mengikuti pengaturan animasi sistem. */
    private void animateIn(View v, float dy, long delay) {
        if (v == null) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(Math.round(dy)));
        v.animate().alpha(1f).translationY(0f)
                .setDuration(380)
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    // ---------- bahasa: tombol bendera + pilihan (pola SwayWall) ----------
    private View flagButton() {
        FlagButton b = new FlagButton(lang);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(40));
        lp.setMargins(dp(8), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLanguageDialog(); }
        });
        return b;
    }

    private void showLanguageDialog() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(12), dp(16), dp(12));
        list.setBackgroundColor(HOME_BG);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("Bahasa"))
                .setView(list)
                .create();
        for (int i = 0; i < Lang.CODES.length; i++) {
            final String code = Lang.CODES[i];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            if (code.equals(lang)) row.setBackground(roundedBg(HOME_SURFACE2, 12));
            FlagButton flag = new FlagButton(code);
            flag.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(40)));
            row.addView(flag);
            TextView name = new TextView(this);
            name.setText(Lang.NAMES[i]);
            name.setTextSize(16);
            name.setTextColor(HOME_TEXT);
            if (code.equals(lang)) name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setPadding(dp(14), 0, 0, 0);
            row.addView(name);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    lang = code;
                    getSharedPreferences("jiplak", MODE_PRIVATE).edit()
                            .putString("lang", lang).apply();
                    dialog.dismiss();
                    showHome();
                }
            });
            list.addView(row);
        }
        dialog.show();
    }

    /** Tombol kecil bergambar bendera + kode bahasa. */
    private class FlagButton extends View {
        private final String code;
        FlagButton(String code) {
            super(MainActivity.this);
            this.code = code;
            setContentDescription(tr("Bahasa") + ": " + code.toUpperCase(Locale.US));
            setClickable(true);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(HOME_SURFACE2);
            canvas.drawRoundRect(new RectF(0, 0, w, h), dp(10), dp(10), p);
            drawFlag(canvas, code, new RectF(dp(6), dp(7), dp(34), h - dp(7)));
            p.setColor(HOME_TEXT);
            p.setFakeBoldText(true);
            p.setTextSize(dp(12));
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(code.toUpperCase(Locale.US), dp(49), h / 2 + dp(5), p);
        }
    }

    private void drawFlag(Canvas canvas, String code, RectF r) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.save();
        Path clip = new Path();
        clip.addRoundRect(r, dp(3), dp(3), Path.Direction.CW);
        canvas.clipPath(clip);
        float w = r.width(), h = r.height();
        if ("id".equals(code)) {
            p.setColor(0xFFE70011); canvas.drawRect(r.left, r.top, r.right, r.top + h / 2, p);
            p.setColor(Color.WHITE); canvas.drawRect(r.left, r.top + h / 2, r.right, r.bottom, p);
        } else if ("en".equals(code)) {
            p.setColor(0xFF012169); canvas.drawRect(r, p);
            p.setColor(Color.WHITE); p.setStrokeWidth(h * 0.22f);
            canvas.drawLine(r.left, r.top, r.right, r.bottom, p);
            canvas.drawLine(r.left, r.bottom, r.right, r.top, p);
            p.setColor(0xFFC8102E); p.setStrokeWidth(h * 0.10f);
            canvas.drawLine(r.left, r.top, r.right, r.bottom, p);
            canvas.drawLine(r.left, r.bottom, r.right, r.top, p);
            p.setColor(Color.WHITE);
            canvas.drawRect(r.centerX() - w * 0.17f, r.top, r.centerX() + w * 0.17f, r.bottom, p);
            canvas.drawRect(r.left, r.centerY() - h * 0.17f, r.right, r.centerY() + h * 0.17f, p);
            p.setColor(0xFFC8102E);
            canvas.drawRect(r.centerX() - w * 0.10f, r.top, r.centerX() + w * 0.10f, r.bottom, p);
            canvas.drawRect(r.left, r.centerY() - h * 0.10f, r.right, r.centerY() + h * 0.10f, p);
        } else if ("ja".equals(code)) {
            p.setColor(Color.WHITE); canvas.drawRect(r, p);
            p.setColor(0xFFBC002D);
            canvas.drawCircle(r.centerX(), r.centerY(), h * 0.30f, p);
        } else if ("ru".equals(code)) {
            p.setColor(Color.WHITE); canvas.drawRect(r.left, r.top, r.right, r.top + h / 3, p);
            p.setColor(0xFF0039A6); canvas.drawRect(r.left, r.top + h / 3, r.right, r.top + 2 * h / 3, p);
            p.setColor(0xFFD52B1E); canvas.drawRect(r.left, r.top + 2 * h / 3, r.right, r.bottom, p);
        } else if ("es".equals(code)) {
            p.setColor(0xFFAA151B); canvas.drawRect(r, p);
            p.setColor(0xFFF1BF00);
            canvas.drawRect(r.left, r.top + h / 4, r.right, r.bottom - h / 4, p);
        }
        canvas.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        p.setColor(0x55000000);
        canvas.drawRoundRect(r, dp(3), dp(3), p);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, tr(s), Toast.LENGTH_LONG).show(); }
}
