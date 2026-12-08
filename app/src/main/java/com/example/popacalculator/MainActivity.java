package com.example.popacalculator;

import android.app.Activity;
import android.app.Dialog;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;
import java.io.File;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.os.Looper;
import android.os.Build;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.SharedPreferences;
import android.util.Base64;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import android.widget.FrameLayout;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

public class MainActivity extends Activity {
    private TextView display, expression;
    private String current = "0", operator = "", stored = "";
    private boolean fresh = true, scientific = false;
    private SharedPreferences prefs;
    private SharedPreferences secureAuthPrefs;
    private final ArrayList<String> calculationHistory = new ArrayList<>();
    private LinearLayout keys;
    private Uri selectedPhoto;
    private Uri cameraPhotoUri;
    private final ArrayList<JSONObject> chatHistory = new ArrayList<>();
    private LinearLayout chatMessages;
    private ScrollView chatScroll;
    private EditText chatInput;
    private AlertDialog chatDialog;
    private TextView typingIndicator;
    private String authToken = "";
    private String accountName = "";
    private String accountUsername = "";
    private EditText authNameInput, authUsernameInput, authPasswordInput;
    private boolean registerMode = false;
    private static final String SOLVER_URL = "https://popa-math-solver.bust1516.workers.dev";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final int LIGHT = 0xfff4f4f4;
    private static final int DARK = 0xff242424;
    private static final int GOLD = 0xff83AFFF;
    private static final int INK = 0xff101010;
    private JSONArray adminUsersData = new JSONArray();
    private Dialog adminProgressDialog;
    private View activePopaToast;
    private final Handler popaToastHandler = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        SharedPreferences legacyPrefs = getSharedPreferences("popa_data", MODE_PRIVATE);
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            SharedPreferences encryptedDataPrefs = EncryptedSharedPreferences.create(
                this, "popa_data_secure", masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            secureAuthPrefs = EncryptedSharedPreferences.create(
                this, "popa_secure_auth", masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
            SharedPreferences.Editor dataEditor = encryptedDataPrefs.edit();
            SharedPreferences.Editor secureEditor = secureAuthPrefs.edit();
            for (Map.Entry<String, ?> entry : legacyPrefs.getAll().entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if ("auth_token".equals(key) || "account_name".equals(key) || "account_username".equals(key)) {
                    if (!secureAuthPrefs.contains(key) && value instanceof String) secureEditor.putString(key, (String) value);
                    continue;
                }
                if (encryptedDataPrefs.contains(key) || value == null) continue;
                if (value instanceof String) dataEditor.putString(key, (String) value);
                else if (value instanceof Boolean) dataEditor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) dataEditor.putInt(key, (Integer) value);
                else if (value instanceof Long) dataEditor.putLong(key, (Long) value);
                else if (value instanceof Float) dataEditor.putFloat(key, (Float) value);
                else if (value instanceof Set<?>) {
                    Set<String> copied = new HashSet<>();
                    for (Object item : (Set<?>) value) if (item instanceof String) copied.add((String) item);
                    dataEditor.putStringSet(key, copied);
                }
            }
            dataEditor.apply();
            secureEditor.apply();
            prefs = encryptedDataPrefs;
            legacyPrefs.edit().clear().apply();
        } catch (Exception securityError) {
            Toast.makeText(this, "Не удалось открыть защищённое хранилище. Обнови приложение и попробуй снова.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        loadSavedData();
        authToken = secureAuthPrefs.getString("auth_token", "");
        accountName = secureAuthPrefs.getString("account_name", "");
        accountUsername = secureAuthPrefs.getString("account_username", "");
        if (authToken.isEmpty()) showAuthScreen(false); else build();
    }

    private Dialog showPopaProgress(String message) {
        Dialog dialog = new Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(26), dp(24), dp(26), dp(22));
        panel.setBackground(tile(0xff151d2b, 24));
        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        panel.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView label = text(message, 13, LIGHT, true);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, dp(16), 0, 0);
        panel.addView(label, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(panel);
        dialog.setCancelable(false);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels * .84f), -2);
        }
        panel.setAlpha(0f);
        panel.setScaleX(.96f);
        panel.setScaleY(.96f);
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start();
        return dialog;
    }

    // In-app notification styled to match POPA instead of the Android toast overlay.
    private void showPopaToast(String message) {
        try {
            ViewGroup decor = (ViewGroup) getWindow().getDecorView();
            if (activePopaToast != null) {
                popaToastHandler.removeCallbacksAndMessages(activePopaToast);
                decor.removeView(activePopaToast);
                activePopaToast = null;
            }
            LinearLayout card = new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(12), dp(18), dp(12));
            card.setBackground(tile(0xff172131, 18));
            View accent = new View(this);
            GradientDrawable accentBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff72a7ff, 0xff9a78ff});
            accentBg.setCornerRadius(dp(3));
            accent.setBackground(accentBg);
            card.addView(accent, new LinearLayout.LayoutParams(dp(4), dp(28)));
            TextView label = text(message, 13, LIGHT, true);
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setMaxLines(3);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
            textLp.setMargins(dp(12), 0, 0, 0);
            card.addView(label, textLp);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(440)),
                -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = dp(28);
            decor.addView(card, lp);
            activePopaToast = card;
            card.setAlpha(0f);
            card.setTranslationY(dp(14));
            card.animate().alpha(1f).translationY(0).setDuration(190).start();
            Runnable dismiss = () -> {
                if (activePopaToast != card) return;
                card.animate().alpha(0f).translationY(dp(10)).setDuration(160)
                    .withEndAction(() -> {
                        if (card.getParent() instanceof ViewGroup) ((ViewGroup) card.getParent()).removeView(card);
                        if (activePopaToast == card) activePopaToast = null;
                    }).start();
            };
            popaToastHandler.postAtTime(dismiss, card, android.os.SystemClock.uptimeMillis() + 2400);
        } catch (Exception ignored) {
            // A toast must never interrupt the app if a window is temporarily unavailable.
        }
    }

    private int dp(float x) {
        return (int)(x * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable tile(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), 0x55777777);
        return d;
    }

    private Typeface loadAppTypeface(boolean bold) {
        try {
            return Typeface.createFromAsset(getAssets(), bold ? "fonts/Inter-SemiBold.ttf" : "fonts/Inter-Regular.ttf");
        } catch (Exception ignored) {
            return Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(loadAppTypeface(bold));
        return t;
    }

    private LinearLayout appRoot, pageContent, bottomNav;
    private AtomGLSurfaceView atomView;
    private int selected3dModel = 0;
    private String activePage = "home";
    private TextView bellCountdownText, bellStatusText, bellPassedText;
    private final Runnable bellTicker = new Runnable() {
        @Override public void run() { if ("bells".equals(activePage)) { updateBellStatus(); mainHandler.postDelayed(this, 1000); } }
    };

    private void build() {
        appRoot = new LinearLayout(this);
        appRoot.setOrientation(LinearLayout.VERTICAL);
        appRoot.setBackground(new MeshyAtmosphereDrawable(getResources().getDisplayMetrics().density));
        appRoot.setPadding(dp(12), dp(10), dp(12), dp(6));
        appRoot.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(12) + insets.getSystemWindowInsetLeft(),
                dp(10) + insets.getSystemWindowInsetTop(),
                dp(12) + insets.getSystemWindowInsetRight(),
                dp(6) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        pageContent = new LinearLayout(this);
        pageContent.setOrientation(LinearLayout.VERTICAL);
        appRoot.addView(pageContent, new LinearLayout.LayoutParams(-1, 0, 1));
        bottomNav = new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setGravity(Gravity.CENTER);
        bottomNav.setPadding(dp(4), dp(5), dp(4), dp(2));
        bottomNav.setBackground(tile(0xff1a1a1a, 18));
        appRoot.addView(bottomNav, new LinearLayout.LayoutParams(-1, dp(62)));
        setContentView(appRoot);
        showPage("home");
    }

    private void showPage(String page) {
        mainHandler.removeCallbacks(bellTicker);
        if (atomView != null && !"3dlab".equals(page)) atomView.onPause();
        activePage = page;
        pageContent.removeAllViews();
        if ("home".equals(page)) buildHomePage();
        else if ("calculator".equals(page)) buildCalculatorPage();
        else if ("chat".equals(page)) buildChatPage();
        else if ("graphs".equals(page)) buildGraphPage();
        else if ("tools".equals(page)) buildToolsPage();
        else if ("history".equals(page)) buildHistoryPage();
        else if ("stats".equals(page)) buildHistoryPage();
        else if ("study".equals(page)) buildStudyPage();
        else if ("more".equals(page)) buildMorePage();
        else if ("schedule".equals(page)) buildSchedulePage(-1);
        else if ("bells".equals(page)) buildBellPage();
        else if ("account".equals(page)) buildAccountPage();
        else if ("admin".equals(page)) buildAdminPage();
        else if ("reference".equals(page)) buildReferencePage();
        else if ("algebra".equals(page)) buildSubjectTopicsPage(true);
        else if ("geometry".equals(page)) buildSubjectTopicsPage(false);
        else if ("planner".equals(page)) buildPlannerPage();

        else if ("3dlab".equals(page)) build3dLabPage();
        buildBottomNav();
        pageContent.post(() -> {
            animatePageTree(pageContent, 0);
            installPressAnimations(pageContent);
            installPressAnimations(bottomNav);
        });
    }


    private void build3dLabPage() {
        addPageHeader("3D-ЛАБОРАТОРИЯ", "ИНТЕРАКТИВНЫЕ МОДЕЛИ · OPENGL");
        LinearLayout intro = new LinearLayout(this);
        intro.setOrientation(LinearLayout.VERTICAL);
        intro.setPadding(dp(16), dp(12), dp(16), dp(12));
        intro.setBackground(tile(0xff111a28, 22));
        TextView modelName = text("АТОМ · МОДЕЛЬ БОРА", 15, LIGHT, true);
        modelName.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        intro.addView(modelName);
        TextView modelInfo = text("Детализированное ядро, три объёмные орбиты и электроны на независимых траекториях.", 11, 0xffaebdd0, false);
        modelInfo.setGravity(Gravity.LEFT);
        modelInfo.setPadding(0, dp(5), 0, 0);
        intro.addView(modelInfo);
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(-1, -2);
        introLp.setMargins(0, 0, 0, dp(8));
        pageContent.addView(intro, introLp);

        LinearLayout modelTabs = new LinearLayout(this);
        modelTabs.setOrientation(LinearLayout.HORIZONTAL);
        modelTabs.setPadding(0, 0, 0, dp(7));
        String[] modelNames = {"АТОМ", "МОЛЕКУЛА", "КРИСТАЛЛ"};
        TextView[] modelButtons = new TextView[modelNames.length];
        for (int i = 0; i < modelNames.length; i++) {
            final int modelIndex = i;
            TextView tab = text(modelNames[i], 10, i == selected3dModel ? INK : LIGHT, true);
            tab.setBackground(tile(i == selected3dModel ? 0xffc7d9ec : 0xff172131, 13));
            LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            tabLp.setMargins(dp(2), 0, dp(2), 0);
            modelTabs.addView(tab, tabLp);
            modelButtons[i] = tab;
            tab.setOnClickListener(v -> {
                selected3dModel = modelIndex;
                atomView.setModel(modelIndex);
                for (int j = 0; j < modelButtons.length; j++) {
                    modelButtons[j].setTextColor(j == selected3dModel ? INK : LIGHT);
                    modelButtons[j].setBackground(tile(j == selected3dModel ? 0xffc7d9ec : 0xff172131, 13));
                }
            });
        }
        pageContent.addView(modelTabs, new LinearLayout.LayoutParams(-1, -2));

        atomView = new AtomGLSurfaceView(this);
        atomView.setModel(selected3dModel);
        LinearLayout.LayoutParams sceneLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        sceneLp.setMargins(0, dp(2), 0, dp(8));
        pageContent.addView(atomView, sceneLp);

        TextView controls = text("ПРОВЕДИ ПАЛЬЦЕМ — ВРАЩЕНИЕ     ·     СВЕДИ / РАЗВЕДИ ПАЛЬЦЫ — МАСШТАБ", 10, 0xffc1cde0, true);
        controls.setBackground(tile(0xff172131, 16));
        controls.setPadding(dp(8), dp(12), dp(8), dp(12));
        pageContent.addView(controls, new LinearLayout.LayoutParams(-1, -2));

        TextView note = text("Электроны движутся автоматически. Потяни модель, чтобы рассмотреть её с любой стороны.", 10, 0xff8e9db2, false);
        note.setPadding(dp(4), dp(8), dp(4), dp(2));
        pageContent.addView(note);
    }

    @Override protected void onPause() {
        if (atomView != null) atomView.onPause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (atomView != null && "3dlab".equals(activePage)) atomView.onResume();
    }

    private void animatePageTree(ViewGroup group, int depth) {
        // Animate only page-level containers. Recursively animating every label and card
        // created dozens of simultaneous property animators on each navigation.
        int count = Math.min(group.getChildCount(), 8);
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (!(child instanceof android.view.SurfaceView)) {
                child.setAlpha(0f);
                child.setTranslationY(dp(12));
                child.animate().alpha(1f).translationY(0f)
                    .setStartDelay(Math.min(i * 35L, 140L))
                    .setDuration(240)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            }
        }
    }

    private void installPressAnimations(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.isClickable()) {
                child.setOnTouchListener((view, event) -> {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start();
                    } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(180)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.25f)).start();
                    }
                    return false;
                });
            }
            if (child instanceof ViewGroup) installPressAnimations((ViewGroup) child);
        }
    }

    private void addPageHeader(String title, String subtitle) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(4), dp(5), dp(4), dp(12));
        TextView t = text(title, 23, LIGHT, true);
        t.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        TextView sub = text(subtitle, 12, 0xff8e9db2, false);
        sub.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        header.addView(t);
        header.addView(sub);
        pageContent.addView(header);
    }

    private void addHomeCard(LinearLayout parent, String icon, String title, String detail, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(12), dp(12));
        card.setBackground(tile(0xff202020, 17));
        TextView glyph = text(icon, 25, GOLD, true);
        glyph.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        card.addView(glyph, new LinearLayout.LayoutParams(-1, dp(37)));
        TextView name = text(title, 15, LIGHT, true);
        name.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        card.addView(name);
        TextView desc = text(detail, 11, 0xffaebdd0, false);
        desc.setGravity(Gravity.LEFT | Gravity.TOP);
        desc.setMaxLines(2);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, dp(32));
        descLp.setMargins(0, dp(3), 0, 0);
        card.addView(desc, descLp);
        card.setOnClickListener(v -> action.run());
        parent.addView(card, new LinearLayout.LayoutParams(-1, dp(112)));
    }

    private void buildHomePage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2), dp(8), dp(2), dp(14));
        scroll.addView(body);
        pageContent.addView(scroll, new LinearLayout.LayoutParams(-1, -1));

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("∑", 27, GOLD, true);
        logo.setBackground(tile(0xff292929, 14));
        brand.addView(logo, new LinearLayout.LayoutParams(dp(50), dp(50)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(12), 0, 0, 0);
        TextView name = text("ПОПА", 22, LIGHT, true); name.setGravity(Gravity.LEFT);
        TextView tagline = text("AI MATH STUDIO", 10, GOLD, true); tagline.setGravity(Gravity.LEFT);
        tagline.setLetterSpacing(0.14f);
        labels.addView(name); labels.addView(tagline);
        brand.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView profile = text("◉", 22, GOLD, true);
        profile.setBackground(tile(0xff243650, 13));
        profile.setOnClickListener(v -> showPage("account"));
        brand.addView(profile, new LinearLayout.LayoutParams(dp(48), dp(48)));
        body.addView(brand);

        TextView welcome = text("Математика — в одном месте", 20, LIGHT, true);
        welcome.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        welcome.setPadding(dp(2), dp(22), dp(2), dp(5));
        body.addView(welcome);
        TextView hint = text("Выбери направление", 12, 0xffaebdd0, false);
        hint.setGravity(Gravity.LEFT);
        hint.setPadding(dp(2), 0, 0, dp(12));
        body.addView(hint);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        addHomeGridCard(row1, "＋", "Калькулятор", "Обычный и научный режимы", () -> showPage("calculator"));
        addHomeGridCard(row1, "✦", "ИИ", "Решение задач и помощь по фото", () -> showAiHub());
        body.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        addHomeGridCard(row2, "▤", "Учёба", "Расписание, формулы и задания", () -> showPage("study"));
        addHomeGridCard(row2, "✧", "3D-лаборатория", "Изучай модели в 3D", () -> showPage("3dlab"));
        body.addView(row2);

        TextView more = text("ЕЩЁ  →", 12, GOLD, true);
        more.setGravity(Gravity.CENTER);
        more.setBackground(tile(0xff202a36, 16));
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(-1, dp(48));
        moreLp.setMargins(dp(3), dp(16), dp(3), dp(4));
        body.addView(more, moreLp);
        more.setOnClickListener(v -> showPage("more"));

        TextView footer = text("ТВОЯ МАТЕМАТИКА. ТВОИ ПРАВИЛА.", 10, 0xff8e9db2, true);
        footer.setPadding(0, dp(12), 0, dp(8));
        body.addView(footer);
    }

    private void showAiHub() {
        Dialog dialog = new Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(18), dp(20), dp(16));
        panel.setBackground(tile(0xff151d2b, 24));
        TextView heading = text("ПОПА ИИ", 20, LIGHT, true);
        TextView subtitle = text("ВЫБЕРИ, ЧЕМ ПОМОЧЬ", 10, 0xff8e9db2, true);
        subtitle.setLetterSpacing(0.12f);
        panel.addView(heading);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.setMargins(0, dp(4), 0, dp(16));
        panel.addView(subtitle, subLp);
        addPhotoChoice(panel, "✦", "ИИ-репетитор", "Задать вопрос и разобрать тему", () -> {
            dialog.dismiss(); openChat(null);
        });
        addPhotoChoice(panel, "▧", "Решить по фото", "Сфотографировать или выбрать задание", () -> {
            dialog.dismiss(); choosePhoto();
        });
        TextView cancel = text("ЗАКРЫТЬ", 12, 0xffaebdd0, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(tile(0xff202c42, 16));
        panel.addView(cancel, new LinearLayout.LayoutParams(-1, dp(46)));
        cancel.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(panel);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels * .9f), -2);
        }
        panel.setAlpha(0f); panel.setTranslationY(dp(14));
        panel.animate().alpha(1f).translationY(0).setDuration(220).start();
    }

    
    private void buildStudyPage() {
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(3),dp(5),dp(3),dp(16));scroll.addView(body);pageContent.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        addPageHeader("УЧЁБА","Расписание, инструменты и программа 8 класса");
        addHomeCard(body,"▤","Расписание","Свои уроки, кабинеты и дни недели",()->showPage("schedule"));
        addHomeCard(body,"⏱","Звонки","Настраиваемое время и таймер",()->showPage("bells"));
        addHomeCard(body,"∑","Алгебра · 8 класс","Все основные темы, формулы и объяснения",()->showPage("algebra"));
        addHomeCard(body,"△","Геометрия · 8 класс","Теоремы, признаки и задачи",()->showPage("geometry"));
        addHomeCard(body,"⌁","Графики","Построение функций",()->showPage("graphs"));
        addHomeCard(body,"✓","Планер","Задания, оценки и заметки",()->showPage("planner"));
        addHomeCard(body,"ƒx","Справочник формул","Краткая шпаргалка по формулам",()->showPage("reference"));
    }

    private void buildSubjectTopicsPage(boolean algebra) {
        String subject=algebra?"АЛГЕБРА":"ГЕОМЕТРИЯ";
        addPageHeader(subject+" · 8 КЛАСС","Выбери тему, чтобы изучить её");
        ScrollView scroll=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(1);list.setPadding(dp(3),0,dp(3),dp(16));scroll.addView(list);pageContent.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        final String[][] topics=algebra?new String[][]{
            {"Рациональные дроби","ОДЗ, сокращение дробей, сложение и вычитание, умножение и деление рациональных выражений.","Дробь определена, когда знаменатель не равен нулю. Сначала находят ОДЗ, затем выполняют действия и сокращают результат."},
            {"Степень с целым показателем","Отрицательная степень, нулевая степень, свойства степеней.","a⁰ = 1 при a ≠ 0; a⁻ⁿ = 1/aⁿ. При умножении степеней с одинаковым основанием показатели складываются."},
            {"Квадратные корни","Арифметический квадратный корень, свойства корней, приближённые значения.","√a — неотрицательное число, квадрат которого равен a. Для действительных чисел требуется a ≥ 0."},
            {"Действительные числа","Рациональные и иррациональные числа, числовая прямая, сравнение.","Рациональные числа можно представить дробью m/n, иррациональные — нельзя."},
            {"Квадратные уравнения","Неполные уравнения, дискриминант, формула корней.","Для ax²+bx+c=0: D=b²−4ac; при D≥0 корни находят по формуле (−b±√D)/(2a)."},
            {"Теорема Виета","Связь корней квадратного уравнения с коэффициентами.","Для приведённого уравнения x²+px+q=0: сумма корней равна −p, произведение равно q."},
            {"Рациональные уравнения","Уравнения с дробями и проверка корней.","Умножают на общий знаменатель с учётом ОДЗ, решают полученное уравнение и проверяют корни."},
            {"Неравенства и числовые промежутки","Линейные неравенства, интервалы, системы неравенств.","При умножении или делении обеих частей на отрицательное число знак неравенства меняется."},
            {"Функции и графики","Функция, область определения, график, чтение значений.","График функции показывает пары (x;y), где y зависит от x."},
            {"Квадратичная функция","Функция y=ax², парабола и её свойства.","График y=ax² — парабола с вершиной в начале координат; знак a задаёт направление ветвей."},
            {"Системы уравнений","Графический способ, подстановка и сложение.","Решение системы — пара значений, которая одновременно удовлетворяет обоим уравнениям."},
            {"Статистика и вероятность","Среднее арифметическое, медиана, размах, простые вероятности.","Среднее — сумма значений, делённая на их количество; вероятность равновозможного события — число подходящих исходов / число всех исходов."}
        }:new String[][]{
            {"Четырёхугольники","Параллелограмм, прямоугольник, ромб, квадрат, трапеция.","Изучаем свойства сторон, углов, диагоналей и признаки распознавания четырёхугольников."},
            {"Площади многоугольников","Площади параллелограмма, треугольника, трапеции и ромба.","Площадь параллелограмма равна произведению основания на высоту; площадь треугольника — половине этого произведения."},
            {"Теорема Пифагора","Связь катетов и гипотенузы прямоугольного треугольника.","В прямоугольном треугольнике квадрат гипотенузы равен сумме квадратов катетов: a²+b²=c²."},
            {"Подобие треугольников","Коэффициент подобия, пропорциональные стороны и углы.","У подобных треугольников соответствующие углы равны, а соответствующие стороны пропорциональны."},
            {"Первый признак подобия","По двум углам.","Если два угла одного треугольника соответственно равны двум углам другого, треугольники подобны."},
            {"Второй признак подобия","По двум пропорциональным сторонам и углу между ними.","Если две стороны одного треугольника пропорциональны двум сторонам другого и углы между ними равны, треугольники подобны."},
            {"Третий признак подобия","По трём пропорциональным сторонам.","Если три стороны одного треугольника пропорциональны трём сторонам другого, треугольники подобны."},
            {"Средняя линия треугольника","Свойство средней линии и её связь с третьей стороной.","Средняя линия треугольника параллельна третьей стороне и равна половине этой стороны."},
            {"Окружность и круг","Хорда, диаметр, радиус, касательная, центральный и вписанный углы.","Диаметр — самая длинная хорда; радиус равен половине диаметра."},
            {"Вписанные и центральные углы","Дуги окружности и углы, опирающиеся на одну дугу.","Вписанный угол, опирающийся на дугу, равен половине соответствующего центрального угла."},
            {"Окружность, описанная около треугольника","Центр описанной окружности и серединные перпендикуляры.","Центр описанной окружности равноудалён от всех трёх вершин треугольника."},
            {"Окружность, вписанная в треугольник","Биссектрисы углов и центр вписанной окружности.","Центр вписанной окружности — точка пересечения биссектрис; она равноудалена от сторон."},
            {"Векторы и координаты","Координаты вектора, длина, сложение и вычитание.","Вектор задаётся направлением и длиной; координаты позволяют выполнять действия покомпонентно."}
        };
        for(int i=0;i<topics.length;i++){
            final String title=topics[i][0],description=topics[i][1],explain=topics[i][2];
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackground(tile(0xff1b2638,14));
            TextView index=text(String.format(Locale.getDefault(),"%02d",i+1),10,GOLD,true);index.setGravity(Gravity.LEFT);
            TextView name=text(title,15,LIGHT,true);name.setGravity(Gravity.LEFT);name.setPadding(0,dp(3),0,dp(3));
            TextView desc=text(description,11,0xffaebdd0,false);desc.setGravity(Gravity.LEFT);
            card.addView(index);card.addView(name);card.addView(desc);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(7));list.addView(card,lp);            card.setOnClickListener(v->{
                String detail=title+"\n\n"+description+"\n\n"+explain;
                String videoQuery = subject + " 8 класс " + title + " подробное объяснение с примерами";
                String videoUrl = "https://www.youtube.com/results?search_query="
                    + android.net.Uri.encode(videoQuery);
                new AlertDialog.Builder(this,R.style.PopaDialogTheme).setTitle(title).setMessage(detail)
                    .setPositiveButton("Изучить с ИИ",(d,w)->startMode("Я изучаю тему 8 класса: "+subject+" — "+title+". Объясни простыми словами, дай формулы и 2 разобранных примера, затем предложи 3 задания для самостоятельной практики."))
                    .setNeutralButton("▶  Видеоурок на YouTube",(d,w)->{
                        try {
                            Intent videoIntent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(videoUrl));
                            startActivity(videoIntent);
                        } catch (Exception openError) {
                            showPopaToast("Не удалось открыть YouTube");
                        }
                    })
                    .setNegativeButton("Закрыть",null).show();
            });
        }
    }


    private void buildMorePage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(3), dp(5), dp(3), dp(16));
        scroll.addView(body);
        pageContent.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        addPageHeader("ЕЩЁ", "Дополнительные возможности");
        addHomeCard(body, "◷", "История и статистика", "Вычисления, сообщения ИИ и прогресс", () -> showPage("history"));
        addHomeCard(body, "◉", "Профиль", "Аккаунт и настройки доступа", () -> showPage("account"));
        addHomeCard(body, "⌘", "Инструменты", "Дополнительные математические функции", () -> showPage("tools"));
    }

    private void addHomeGridCard(LinearLayout row, String icon, String title, String detail, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(12), dp(8), dp(9));
        card.setBackground(tile(0xff1b2638, 16));
        TextView glyph = text(icon, 23, GOLD, true); glyph.setGravity(Gravity.LEFT);
        card.addView(glyph, new LinearLayout.LayoutParams(-1, dp(34)));
        TextView label = text(title, 13, LIGHT, true); label.setGravity(Gravity.LEFT);
        card.addView(label);
        TextView sub = text(detail, 10, 0xffaebdd0, false); sub.setGravity(Gravity.LEFT);
        sub.setMaxLines(2);
        card.addView(sub, new LinearLayout.LayoutParams(-1, dp(29)));
        card.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(112), 1);
        lp.setMargins(dp(3), dp(4), dp(3), dp(4));
        row.addView(card, lp);
    }

    private void buildAccountPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(4), dp(8), dp(4), dp(20));
        scroll.addView(box);
        pageContent.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        addPageHeader("ТВОЙ ПРОФИЛЬ", "Аккаунт ПОПА");
        TextView avatar = text("◉", 42, GOLD, true);
        avatar.setBackground(tile(0xff243650, 22));
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(dp(86), dp(86));
        avatarLp.gravity = Gravity.CENTER_HORIZONTAL;
        avatarLp.setMargins(0, dp(18), 0, dp(12));
        box.addView(avatar, avatarLp);
        TextView name = text(accountName.isEmpty() ? "Пользователь" : accountName, 23, LIGHT, true);
        box.addView(name);
        TextView login = text("@" + accountUsername, 13, 0xff8e9db2, false);
        box.addView(login);
        TextView privacy = text("В аккаунте хранится только имя и логин. Пароль не отображается и хранится на сервере в защищённом виде.", 12, 0xffaebdd0, false);
        privacy.setGravity(Gravity.LEFT);
        privacy.setPadding(dp(12), dp(12), dp(12), dp(12));
        privacy.setBackground(tile(0xff1b2638, 12));
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(-1, -2);
        infoLp.setMargins(0, dp(18), 0, dp(12));
        box.addView(privacy, infoLp);
        TextView admin = text("▣  АДМИН-ПАНЕЛЬ · СПИСОК ПОЛЬЗОВАТЕЛЕЙ", 13, INK, true);
        admin.setBackground(tile(GOLD, 12));
        admin.setPadding(dp(10), 0, dp(10), 0);
        admin.setOnClickListener(v -> showAdminPasswordDialog());
        box.addView(admin, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView logoutAll = text("ЗАВЕРШИТЬ ВСЕ СЕАНСЫ", 12, LIGHT, true);
        logoutAll.setBackground(tile(0xff3a2630, 12));
        logoutAll.setOnClickListener(v -> new AlertDialog.Builder(this, R.style.PopaDialogTheme)
            .setTitle("Завершить все сеансы?")
            .setMessage("ПОПА выйдет из аккаунта на всех устройствах, включая это.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Завершить", (dialog, which) -> {
                final String tokenToRevoke = authToken;
                Dialog progress = showPopaProgress("Завершаем сеансы...");
                new Thread(() -> {
                    String error = null;
                    try { postWorkerJson("/auth/logout-all", new JSONObject(), null, true, tokenToRevoke); }
                    catch (Exception e) { error = e.getMessage() == null ? "Не удалось завершить сеансы." : e.getMessage(); }
                    final String resultError = error;
                    mainHandler.post(() -> {
                        if (progress.isShowing()) progress.dismiss();
                        if (resultError != null) { showStyledMessage("Не получилось", resultError); return; }
                        secureAuthPrefs.edit().remove("auth_token").remove("account_name").remove("account_username").apply();
                        authToken = ""; accountName = ""; accountUsername = "";
                        showAuthScreen(false);
                        showPopaToast("Все сеансы завершены");
                    });
                }).start();
            }).show());
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(-1, dp(48));
        allLp.setMargins(0, dp(10), 0, 0);
        box.addView(logoutAll, allLp);
        TextView logout = text("ВЫЙТИ ИЗ АККАУНТА", 12, LIGHT, true);
        logout.setBackground(tile(0xff303030, 12));
        logout.setOnClickListener(v -> {
            final String oldToken = authToken;
            new Thread(() -> {
                try { postWorkerJson("/auth/logout", new JSONObject(), null, true, oldToken); } catch (Exception ignored) {}
            }).start();
            secureAuthPrefs.edit().remove("auth_token").remove("account_name").remove("account_username").apply();
            authToken = ""; accountName = ""; accountUsername = "";
            showAuthScreen(false);
        });
        LinearLayout.LayoutParams logoutLp = new LinearLayout.LayoutParams(-1, dp(48));
        logoutLp.setMargins(0, dp(10), 0, 0);
        box.addView(logout, logoutLp);
    }

    private void showAdminPasswordDialog() {
        Dialog dialog = new Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(24), dp(24), dp(24), dp(20));
        panel.setBackground(tile(0xff1d1d1d, 28));
        TextView icon = text("⌘", 34, GOLD, true); icon.setGravity(Gravity.LEFT); panel.addView(icon);
        TextView title = text("Панель администратора", 21, LIGHT, true); title.setGravity(Gravity.LEFT); panel.addView(title);
        TextView subtitle = text("Введи пароль доступа, чтобы открыть список пользователей.", 13, 0xffa5a5a5, false);
        subtitle.setGravity(Gravity.LEFT); subtitle.setPadding(0, dp(5), 0, dp(18)); panel.addView(subtitle);
        EditText password = new EditText(this); password.setSingleLine(true); password.setInputType(129);
        password.setHint("Пароль администратора"); password.setTextColor(LIGHT); password.setHintTextColor(0xff888888);
        password.setPadding(dp(16), dp(12), dp(16), dp(12)); password.setBackground(tile(0xff292929, 18));
        panel.addView(password, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView open = text("ОТКРЫТЬ ПАНЕЛЬ", 13, INK, true); open.setBackground(tile(GOLD, 18));
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(-1, dp(52)); openLp.setMargins(0, dp(16), 0, dp(8)); panel.addView(open, openLp);
        TextView cancel = text("Отмена", 13, 0xffbdbdbd, true); cancel.setBackground(tile(0xff292929, 18)); panel.addView(cancel, new LinearLayout.LayoutParams(-1, dp(48)));
        open.setOnClickListener(v -> { String value=password.getText().toString(); dialog.dismiss(); loadAdminUsers(value); });
        cancel.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(panel); dialog.show();
        if (dialog.getWindow()!=null) { dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent); dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.88f), -2); }
        panel.setAlpha(0f); panel.setScaleX(.94f); panel.setScaleY(.94f); panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
    }

    private void loadAdminUsers(String adminPassword) {
        adminProgressDialog = new Dialog(this);
        LinearLayout loading = new LinearLayout(this); loading.setOrientation(LinearLayout.VERTICAL); loading.setGravity(Gravity.CENTER);
        loading.setPadding(dp(28),dp(26),dp(28),dp(26)); loading.setBackground(tile(0xff202020,24));
        loading.addView(new ProgressBar(this),new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView label=text("Загружаем пользователей…",14,LIGHT,true);
        LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2); labelLp.setMargins(0,dp(14),0,0); loading.addView(label,labelLp);
        adminProgressDialog.setContentView(loading); adminProgressDialog.setCancelable(false); adminProgressDialog.show();
        if(adminProgressDialog.getWindow()!=null){adminProgressDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);adminProgressDialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.78f),-2);}
        new Thread(() -> {
            try {
                JSONObject result=postWorkerJson("/admin/users",new JSONObject(),adminPassword,true);
                JSONArray users=result.optJSONArray("users");
                mainHandler.post(() -> { if(adminProgressDialog!=null&&adminProgressDialog.isShowing())adminProgressDialog.dismiss(); adminUsersData=users==null?new JSONArray():users; showPage("admin"); });
            } catch(Exception e) {
                String error=e.getMessage()==null?"Не удалось загрузить список.":e.getMessage();
                mainHandler.post(() -> {if(adminProgressDialog!=null&&adminProgressDialog.isShowing())adminProgressDialog.dismiss();showStyledMessage("Не удалось открыть панель",error);});
            }
        }).start();
    }

    private void buildAdminPage() {
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(4),dp(8),dp(4),dp(24));scroll.addView(root);
        pageContent.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(4),dp(5),dp(4),dp(12));
        TextView headerTitle=text("АДМИНИСТРАТОР",23,LIGHT,true);headerTitle.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        TextView headerSub=text("Управление аккаунтами ПОПА",12,0xff999999,false);headerSub.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        header.addView(headerTitle);header.addView(headerSub);root.addView(header);
        LinearLayout summary=new LinearLayout(this);summary.setOrientation(LinearLayout.VERTICAL);summary.setPadding(dp(20),dp(18),dp(20),dp(18));summary.setBackground(tile(0xff202020,24));
        TextView count=text(String.valueOf(adminUsersData.length()),32,LIGHT,true);count.setGravity(Gravity.LEFT);
        TextView caption=text("ЗАРЕГИСТРИРОВАННЫХ ПОЛЬЗОВАТЕЛЕЙ",10,0xffa0a0a0,true);caption.setGravity(Gravity.LEFT);
        summary.addView(count);summary.addView(caption);root.addView(summary);
        TextView section=text("ПОЛЬЗОВАТЕЛИ",11,GOLD,true);section.setGravity(Gravity.LEFT);section.setPadding(dp(4),dp(22),0,dp(8));root.addView(section);
        if(adminUsersData.length()==0){TextView empty=text("Пока никто не зарегистрировался.",14,0xffaaaaaa,false);empty.setPadding(dp(16),dp(22),dp(16),dp(22));empty.setBackground(tile(0xff202020,22));root.addView(empty);}
        else for(int i=0;i<adminUsersData.length();i++){
            JSONObject user=adminUsersData.optJSONObject(i);if(user==null)continue;
            LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(14),dp(13),dp(14),dp(13));card.setBackground(tile(0xff202020,20));
            String person=user.optString("name","Без имени");TextView avatar=text(person.substring(0,1).toUpperCase(Locale.ROOT),18,INK,true);avatar.setBackground(tile(GOLD,24));card.addView(avatar,new LinearLayout.LayoutParams(dp(42),dp(42)));
            LinearLayout details=new LinearLayout(this);details.setOrientation(LinearLayout.VERTICAL);details.setPadding(dp(12),0,0,0);
            TextView name=text(person,15,LIGHT,true);name.setGravity(Gravity.LEFT);
            TextView login=text("@"+user.optString("username",""),12,0xffa0a0a0,false);login.setGravity(Gravity.LEFT);
            TextView created=text(user.optString("createdAt","").replace("T"," ").replace("Z"," UTC"),10,0xff777777,false);created.setGravity(Gravity.LEFT);
            details.addView(name);details.addView(login);details.addView(created);card.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,0,0,dp(8));root.addView(card,cp);
            card.setAlpha(0f);card.setTranslationY(dp(12));card.animate().alpha(1f).translationY(0).setStartDelay(i*45L).setDuration(230).start();
        }
        TextView refresh=text("ОБНОВИТЬ СПИСОК",12,INK,true);refresh.setBackground(tile(GOLD,18));LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(50));rp.setMargins(0,dp(14),0,dp(8));root.addView(refresh,rp);refresh.setOnClickListener(v->showAdminPasswordDialog());
        TextView back=text("НАЗАД В ПРОФИЛЬ",12,LIGHT,true);back.setBackground(tile(0xff292929,18));root.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));back.setOnClickListener(v->showPage("account"));
    }

    private void showStyledMessage(String title, String message) {
        Dialog dialog=new Dialog(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(22),dp(22),dp(22),dp(18));panel.setBackground(tile(0xff202020,24));
        TextView heading=text(title,19,LIGHT,true);heading.setGravity(Gravity.LEFT);panel.addView(heading);
        TextView body=text(message,13,0xffaaaaaa,false);body.setGravity(Gravity.LEFT);body.setPadding(0,dp(8),0,dp(18));panel.addView(body);
        TextView ok=text("ПОНЯТНО",12,INK,true);ok.setBackground(tile(GOLD,16));panel.addView(ok,new LinearLayout.LayoutParams(-1,dp(48)));ok.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(panel);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.86f),-2);}
        panel.setAlpha(0f);panel.setScaleX(.95f);panel.setScaleY(.95f);panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start();
    }

    private void showAuthScreen(boolean register) {
        registerMode = register;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.setBackgroundColor(INK);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView logo = text("∑", 54, GOLD, true);
        logo.setBackground(tile(0xff243650, 24));
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(100), dp(100));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoLp.setMargins(0, dp(26), 0, dp(16));
        content.addView(logo, logoLp);
        TextView title = text("ПОПА", 29, LIGHT, true);
        content.addView(title);
        TextView subtitle = text(register ? "СОЗДАЙ СВОЙ АККАУНТ" : "ВОЙДИ В СВОЙ АККАУНТ", 11, GOLD, true);
        subtitle.setPadding(0, dp(3), 0, dp(20));
        content.addView(subtitle);
        if (register) {
            authNameInput = authField("Твоё имя", 1);
            content.addView(authNameInput, authInputParams());
        } else authNameInput = null;
        authUsernameInput = authField("Логин (латиница, цифры, _)", 1);
        content.addView(authUsernameInput, authInputParams());
        authPasswordInput = authField(register ? "Пароль (минимум 8 символов)" : "Пароль", 129);
        content.addView(authPasswordInput, authInputParams());
        TextView submit = text(register ? "ЗАРЕГИСТРИРОВАТЬСЯ" : "ВОЙТИ", 13, INK, true);
        submit.setBackground(tile(GOLD, 13));
        submit.setOnClickListener(v -> submitAuth());
        LinearLayout.LayoutParams submitLp = new LinearLayout.LayoutParams(-1, dp(52));
        submitLp.setMargins(0, dp(10), 0, dp(12));
        content.addView(submit, submitLp);
        TextView toggle = text(register ? "Уже есть аккаунт? Войти" : "Нет аккаунта? Зарегистрироваться", 13, LIGHT, true);
        toggle.setOnClickListener(v -> showAuthScreen(!registerMode));
        content.addView(toggle);
        TextView note = text("Используй только имя или никнейм. Не указывай фамилию, адрес или другие личные данные.", 11, 0xffaebdd0, false);
        note.setPadding(dp(8), dp(20), dp(8), dp(8));
        content.addView(note);
        setContentView(root);
    }

    private EditText authField(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(LIGHT);
        field.setHintTextColor(0xff8e9db2);
        field.setHint(hint);
        field.setInputType(inputType);
        field.setPadding(dp(14), dp(10), dp(14), dp(10));
        field.setBackground(tile(0xff1b2638, 12));
        return field;
    }

    private LinearLayout.LayoutParams authInputParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.setMargins(0, 0, 0, dp(10));
        return lp;
    }

    private void submitAuth() {
        String firstName = authNameInput == null ? "" : authNameInput.getText().toString().trim();
        String username = authUsernameInput.getText().toString().trim();
        String password = authPasswordInput.getText().toString();
        if (registerMode && firstName.isEmpty()) {
            showPopaToast("Введи имя"); return;
        }
        if (username.isEmpty() || password.isEmpty()) {
            showPopaToast("Заполни логин и пароль"); return;
        }
        if (registerMode && password.length() < 8) {
            showPopaToast("Пароль должен быть не короче 8 символов"); return;
        }
        Dialog progress = showPopaProgress(registerMode ? "Создаём аккаунт..." : "Выполняем вход...");
        boolean registering = registerMode;
        new Thread(() -> {
            try {
                JSONObject payload = new JSONObject();
                if (registering) payload.put("firstName", firstName);
                payload.put("username", username);
                payload.put("password", password);
                JSONObject response = postWorkerJson(registering ? "/auth/register" : "/auth/login", payload, null, false);
                String token = response.optString("token", "");
                if (token.isEmpty()) throw new Exception("Сервер не вернул токен входа.");
                String name = response.optString("name", firstName);
                String login = response.optString("username", username);
                secureAuthPrefs.edit().putString("auth_token", token).putString("account_name", name)
                    .putString("account_username", login).apply();
                mainHandler.post(() -> {
                    progress.dismiss();
                    authToken = token; accountName = name; accountUsername = login;
                    showPopaToast(registering ? "Аккаунт создан!" : "С возвращением!");
                    build();
                });
            } catch (Exception e) {
                String error = e.getMessage() == null ? "Не удалось выполнить запрос." : e.getMessage();
                mainHandler.post(() -> {
                    progress.dismiss();
                    new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("Не получилось").setMessage(error).setPositiveButton("ОК", null).show();
                });
            }
        }).start();
    }

    private JSONObject postWorkerJson(String path, JSONObject payload, String adminPassword, boolean withAuth) throws Exception {
        return postWorkerJson(path, payload, adminPassword, withAuth, null);
    }

    private JSONObject postWorkerJson(String path, JSONObject payload, String adminPassword, boolean withAuth, String bearerOverride) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(SOLVER_URL + path).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if (adminPassword != null) connection.setRequestProperty("X-Admin-Password", adminPassword);
            String bearer = bearerOverride == null ? authToken : bearerOverride;
            if (withAuth && !bearer.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + bearer);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes("UTF-8"));
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            String responseText;
            try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096]; int count;
                while (input != null && (count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                responseText = output.toString("UTF-8");
            }
            JSONObject response = new JSONObject(responseText);
            if (status < 200 || status >= 300) throw new Exception(response.optString("error", "Ошибка сервера."));
            return response;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void buildCalculatorPage() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2), dp(3), dp(2), 0);
        pageContent.addView(body, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("КАЛЬКУЛЯТОР", 19, LIGHT, true);
        title.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(42), 1));
        TextView mode = text(scientific ? "123" : "ƒx", 15, GOLD, true);
        mode.setBackground(tile(DARK, 10));
        mode.setPadding(dp(16), 0, dp(16), 0);
        mode.setOnClickListener(v -> { scientific = !scientific; showPage("calculator"); });
        header.addView(mode, new LinearLayout.LayoutParams(-2, dp(40)));
        body.addView(header);

        TextView photo = text("▧  РЕШИТЬ ПРИМЕР ПО ФОТО", 13, INK, true);
        photo.setBackground(tile(GOLD, 11));
        photo.setOnClickListener(v -> choosePhoto());
        LinearLayout.LayoutParams photoLp = new LinearLayout.LayoutParams(-1, dp(43));
        photoLp.setMargins(0, dp(5), 0, dp(6));
        body.addView(photo, photoLp);

        expression = text("", 15, 0xffc1cde0, false);
        expression.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        body.addView(expression, new LinearLayout.LayoutParams(-1, dp(28)));
        display = text(current, 43, LIGHT, true);
        display.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        display.setSingleLine(true);
        body.addView(display, new LinearLayout.LayoutParams(-1, dp(72)));
        TextView motto = text("SCIENTIFIC CALCULATOR", 10, 0xff8e9db2, true);
        body.addView(motto, new LinearLayout.LayoutParams(-1, dp(22)));
        keys = new LinearLayout(this);
        keys.setOrientation(LinearLayout.VERTICAL);
        ScrollView keyScroll = new ScrollView(this);
        keyScroll.setFillViewport(false);
        keyScroll.addView(keys);
        body.addView(keyScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        buildKeys();
        show();
    }

    private void buildChatPage() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(2), dp(3), dp(2), dp(5));
        pageContent.addView(panel, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon = text("✦", 25, GOLD, true);
        icon.setBackground(tile(0xff243650, 12));
        heading.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(10), 0, 0, 0);
        TextView title = text("ПОПА ИИ", 17, LIGHT, true); title.setGravity(Gravity.LEFT);
        TextView sub = text("МАТЕМАТИЧЕСКИЙ ПОМОЩНИК", 9, GOLD, true); sub.setGravity(Gravity.LEFT);
        names.addView(title); names.addView(sub);
        heading.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        TextView clear = text("＋", 25, GOLD, true);
        clear.setOnClickListener(v -> {
            chatHistory.clear(); saveChatHistory(); chatMessages.removeAllViews();
            appendChatMessage("assistant", "Новый диалог начат! Отправь пример или задай вопрос.");
        });
        heading.addView(clear, new LinearLayout.LayoutParams(dp(42), dp(42)));
        panel.addView(heading);

        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setBackground(tile(0xff191919, 16));
        chatScroll.addView(chatMessages);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollLp.setMargins(0, dp(9), 0, dp(9));
        panel.addView(chatScroll, scrollLp);

        if (chatHistory.isEmpty()) {
            appendChatMessage("assistant", "Привет! Я ПОПА ИИ. Можешь отправить пример, фотографию или задать любой вопрос по математике.");
        } else {
            for (int i=0; i<chatHistory.size(); i++) {
                JSONObject item = chatHistory.get(i);
                appendChatMessage(item.optString("role", "assistant"), item.optString("content", ""));
            }
        }

        LinearLayout composer = new LinearLayout(this);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        chatInput = new EditText(this);
        chatInput.setTextColor(LIGHT);
        chatInput.setHintTextColor(0xff8e9db2);
        chatInput.setHint("Напиши сообщение...");
        chatInput.setTextSize(15);
        chatInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        chatInput.setBackground(tile(DARK, 12));
        composer.addView(chatInput, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView photo = text("▧", 21, GOLD, true);
        photo.setOnClickListener(v -> choosePhoto());
        LinearLayout.LayoutParams photoLp = new LinearLayout.LayoutParams(dp(43), dp(50));
        photoLp.setMargins(dp(5), 0, dp(4), 0);
        composer.addView(photo, photoLp);
        TextView send = text("➤", 21, INK, true);
        send.setBackground(tile(GOLD, 12));
        send.setOnClickListener(v -> {
            String question = chatInput.getText().toString().trim();
            if (!question.isEmpty()) {
                chatInput.setText("");
                appendChatMessage("user", question);
                sendChatMessage(question);
            }
        });
        composer.addView(send, new LinearLayout.LayoutParams(dp(52), dp(50)));
        panel.addView(composer);
    }

    private void buildGraphPage() {
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(3),dp(5),dp(3),dp(5));pageContent.addView(box,new LinearLayout.LayoutParams(-1,-1));
        addPageHeader("ГРАФИКИ","Несколько функций · масштаб · таблица значений");
        EditText input=new EditText(this);input.setText("x^2; sin(x); 2*x+1");input.setHint("Функции через точку с запятой");input.setSingleLine(false);input.setTextColor(LIGHT);input.setHintTextColor(0xff8e9db2);input.setPadding(dp(12),dp(8),dp(12),dp(8));input.setBackground(tile(DARK,10));box.addView(input,new LinearLayout.LayoutParams(-1,dp(54)));
        GraphView graph=new GraphView(this,"x^2;sin(x);2*x+1");LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,0,1);gp.setMargins(0,dp(8),0,dp(6));box.addView(graph,gp);
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(0);
        TextView draw=text("ПОСТРОИТЬ",11,INK,true);draw.setBackground(tile(GOLD,9));TextView minus=text("− МАСШТАБ",11,LIGHT,true);minus.setBackground(tile(DARK,9));TextView plus=text("+ МАСШТАБ",11,LIGHT,true);plus.setBackground(tile(DARK,9));
        for(TextView t:new TextView[]{draw,minus,plus}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);lp.setMargins(dp(2),0,dp(2),0);controls.addView(t,lp);}
        box.addView(controls);TextView table=text("Таблица значений появится после построения.",11,0xffc1cde0,false);table.setGravity(Gravity.LEFT);table.setPadding(dp(3),dp(7),dp(3),dp(3));box.addView(table);
        draw.setOnClickListener(v->{String f=input.getText().toString().trim();if(f.isEmpty()){input.setError("Введи хотя бы одну функцию");return;}graph.setFormula(f);graph.invalidate();StringBuilder values=new StringBuilder("ТАБЛИЦА ЗНАЧЕНИЙ\n");for(int x=-3;x<=3;x++){values.append("x=").append(x);for(String part:f.split("[;\\n]")){String expr=part.trim();if(expr.isEmpty())continue;try{values.append("  |  ").append(expr).append(": ").append(fmt(new ExpressionParser(expr,x).parse()));}catch(Exception e){values.append("  |  ошибка");}}values.append("\n");}table.setText(values.toString());});
        plus.setOnClickListener(v->{graph.zoom=Math.min(4f,graph.zoom*1.25f);graph.invalidate();});minus.setOnClickListener(v->{graph.zoom=Math.max(.35f,graph.zoom/1.25f);graph.invalidate();});
    }

    private void buildToolsPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(3), dp(5), dp(3), dp(12));
        scroll.addView(body);
        pageContent.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        addPageHeader("ИНСТРУМЕНТЫ", "Умные режимы для решения задач");
        addHomeCard(body, "✓", "Проверка решения", "Найди ошибки и получи объяснение", () -> startMode("ПРОВЕРКА РЕШЕНИЯ: независимо проверь моё решение, найди ошибки, объясни исправления и покажи правильный ход."));
        addHomeCard(body, "📐", "Геометрия", "Дано, найти, формулы и доказательства", () -> startMode("ПОМОЩНИК ПО ГЕОМЕТРИИ: выписывай дано и найти, подбирай теоремы и формулы, объясняй каждый шаг."));
        addHomeCard(body, "🎓", "Репетитор", "Объясняй темы простыми шагами", () -> startMode("РЕЖИМ РЕПЕТИТОРА: объясняй простыми словами и небольшими шагами, приводи пример и проверяй понимание."));
        addHomeCard(body, "▤", "Расписание уроков", "Уроки, кабинеты и расписание звонков", () -> showPage("schedule"));
        addHomeCard(body, "📚", "Справочник формул", "Поиск по школьным темам", () -> showPage("reference"));
        addHomeCard(body, "✓", "Учебный планер", "Задания, оценки и напоминания", () -> showPage("planner"));
    }

    private void buildHistoryPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(3), dp(5), dp(3), dp(16));
        scroll.addView(body);
        pageContent.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        addPageHeader("ИСТОРИЯ И СТАТИСТИКА", "Твои вычисления и активность в ПОПА");

        addHomeCard(body, "＝", "Вычисления", calculationHistory.size() + " сохранено", () -> {
            if (calculationHistory.isEmpty()) {
                showStyledMessage("История вычислений", "Здесь появятся твои решения.");
            } else {
                StringBuilder all = new StringBuilder();
                for (String line : calculationHistory) all.append(line).append("\\n\\n");
                showStyledMessage("Последние вычисления", all.toString());
            }
        });
        addHomeCard(body, "✦", "Сообщения ИИ", chatHistory.size() + " сообщений в текущем чате", () -> openChat(null));
        addHomeCard(body, "ƒx", "Научный режим", scientific ? "Включён" : "Выключен", () -> {
            scientific = !scientific;
            showPage("history");
        });

        TextView section = text("СОХРАНЁННЫЕ ВЫЧИСЛЕНИЯ", 12, GOLD, true);
        section.setGravity(Gravity.LEFT);
        section.setPadding(dp(2), dp(16), 0, dp(8));
        body.addView(section);
        if (calculationHistory.isEmpty()) {
            TextView empty = text("Здесь появятся твои вычисления.", 14, 0xffaebdd0, false);
            empty.setGravity(Gravity.LEFT);
            body.addView(empty);
        } else {
            for (String line : calculationHistory) {
                TextView item = text(line, 14, LIGHT, false);
                item.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
                item.setPadding(dp(13), dp(9), dp(13), dp(9));
                item.setBackground(tile(0xff1b2638, 12));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(0, 0, 0, dp(6));
                body.addView(item, lp);
                item.setOnClickListener(v -> {
                    int eq = line.lastIndexOf(" = ");
                    if (eq >= 0) { current = line.substring(eq + 3); fresh = true; showPage("calculator"); }
                });
            }
        }
        TextView clear = text("ОЧИСТИТЬ ИСТОРИЮ", 12, GOLD, true);
        clear.setBackground(tile(DARK, 18));
        clear.setOnClickListener(v -> showClearHistoryDialog());
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(-1, dp(44));
        clearLp.setMargins(0, dp(10), 0, 0);
        body.addView(clear, clearLp);
    }


    private void showClearHistoryDialog() {
        Dialog dialog=new Dialog(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER_HORIZONTAL);panel.setPadding(dp(24),dp(22),dp(24),dp(20));panel.setBackground(tile(0xff202020,28));
        TextView icon=text("⌫",38,GOLD,true);panel.addView(icon,new LinearLayout.LayoutParams(-1,dp(56)));icon.setRotation(-8f);icon.animate().rotation(8f).setDuration(420).withEndAction(()->icon.animate().rotation(-8f).setDuration(420).start()).start();
        TextView title=text("Очистить историю?",20,LIGHT,true);panel.addView(title);
        TextView detail=text("Все сохранённые вычисления будут удалены. Это действие нельзя отменить.",13,0xffa5a5a5,false);detail.setPadding(0,dp(8),0,dp(18));panel.addView(detail);
        TextView confirm=text("ОЧИСТИТЬ",12,INK,true);confirm.setBackground(tile(GOLD,18));panel.addView(confirm,new LinearLayout.LayoutParams(-1,dp(50)));
        TextView cancel=text("Отмена",13,LIGHT,true);cancel.setBackground(tile(0xff2b2b2b,18));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(48));cp.setMargins(0,dp(8),0,0);panel.addView(cancel,cp);
        confirm.setOnClickListener(v->{calculationHistory.clear();prefs.edit().remove("calc_history").apply();dialog.dismiss();showPage("history");});cancel.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(panel);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.88f),-2);}
        panel.setAlpha(0f);panel.setScaleX(.92f);panel.setScaleY(.92f);panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).start();
    }

    

    private static final String[] SCHOOL_DAYS = {"ПОНЕДЕЛЬНИК","ВТОРНИК","СРЕДА","ЧЕТВЕРГ","ПЯТНИЦА"};
    private static final String[][] DEFAULT_SUBJECTS = {
        {"РОВ","Технология","Русский язык","Химия","Информатика","Алгебра","Алгебра",""},
        {"","История","Физика","Английский язык","Русский язык","Русский язык","Биология","Геометрия"},
        {"Авангард","","","Химия","Литература","Алгебра","География","ВИС"},
        {"РОВ","Физкультура","Физика","Литература","Биология","Английский язык","Геометрия",""},
        {"","Физкультура","Химия","География","История","Алгебра","Английский язык",""}
    };
    private static final String[][] DEFAULT_ROOMS = {
        {"—","45","29","23","37","28","28",""},
        {"","41","32","26","29","29","36","28"},
        {"—","","","37","29","28","36","28"},
        {"—","—","32","29","46","23, библиотека 26","28",""},
        {"","—","42","36","41","28","библиотека",""}
    };
    private static final String[] DEFAULT_BELLS = {"8:00–8:40","8:50–9:30","9:50–10:30","10:50–11:30","11:40–12:20","12:30–13:10","13:25–14:05","14:20–15:05"};

    private String schoolDayKey(int day) { return "school_"+(accountUsername.isEmpty()?"guest":accountUsername)+"_day_"+day; }
    private String schoolBellsKey() { return "school_"+(accountUsername.isEmpty()?"guest":accountUsername)+"_bells"; }

    private void ensureSchoolDefaults() {
        for(int d=0;d<5;d++) {
            String key=schoolDayKey(d);
            if(!prefs.contains(key)) {
                JSONArray a=new JSONArray();
                for(int i=0;i<8;i++) {
                    JSONObject o=new JSONObject();
                    try{o.put("subject",DEFAULT_SUBJECTS[d][i]);o.put("room",DEFAULT_ROOMS[d][i]);a.put(o);}catch(Exception ignored){}
                }
                prefs.edit().putString(key,a.toString()).apply();
            }
        }
        if(!prefs.contains(schoolBellsKey())) {
            JSONArray a=new JSONArray();for(String v:DEFAULT_BELLS)a.put(v);
            prefs.edit().putString(schoolBellsKey(),a.toString()).apply();
        }
    }

    private JSONArray getSchoolDay(int day) {
        ensureSchoolDefaults();        try{return new JSONArray(prefs.getString(schoolDayKey(day),"[]"));}catch(Exception e){return new JSONArray();}
    }
    private JSONArray getSchoolBells() {
        ensureSchoolDefaults();
        try{return new JSONArray(prefs.getString(schoolBellsKey(),"[]"));}catch(Exception e){return new JSONArray();}
    }
    private String bellAt(int index) {
        JSONArray a=getSchoolBells();
        return index>=0&&index<a.length()?a.optString(index,index<8?DEFAULT_BELLS[index]:""):"";
    }
    private String bellStart(String range) {
        if(range==null)return "";String[] p=range.split("[–-]");return p.length>0?p[0].trim():"";
    }
    private String bellEnd(String range) {
        if(range==null)return "";String[] p=range.split("[–-]");return p.length>1?p[1].trim():"";
    }
    private void showScheduleEditor(int day) {
        JSONArray saved=getSchoolDay(day);
        LinearLayout form=new LinearLayout(this);form.setOrientation(1);form.setPadding(dp(8),dp(4),dp(8),dp(4));
        EditText[] names=new EditText[8],rooms=new EditText[8];
        for(int i=0;i<8;i++){
            JSONObject item=saved.optJSONObject(i);
            TextView label=text("УРОК "+(i+1),11,GOLD,true);label.setGravity(Gravity.LEFT);form.addView(label);
            LinearLayout row=new LinearLayout(this);
            names[i]=new EditText(this);names[i].setSingleLine(true);names[i].setTextColor(LIGHT);names[i].setHintTextColor(0xff8e9db2);names[i].setHint("Предмет");names[i].setText(item==null?"":item.optString("subject",""));
            rooms[i]=new EditText(this);rooms[i].setSingleLine(true);rooms[i].setTextColor(LIGHT);rooms[i].setHintTextColor(0xff8e9db2);rooms[i].setHint("Кабинет");rooms[i].setText(item==null?"":item.optString("room",""));
            row.addView(names[i],new LinearLayout.LayoutParams(0,dp(48),2));row.addView(rooms[i],new LinearLayout.LayoutParams(0,dp(48),1));form.addView(row);
        }
        ScrollView sc=new ScrollView(this);sc.addView(form);
        new AlertDialog.Builder(this,R.style.PopaDialogTheme).setTitle("Настроить · "+SCHOOL_DAYS[day]).setView(sc)
            .setPositiveButton("Сохранить",(d,w)->{
                JSONArray out=new JSONArray();
                for(int i=0;i<8;i++){JSONObject o=new JSONObject();try{o.put("subject",names[i].getText().toString().trim());o.put("room",rooms[i].getText().toString().trim());out.put(o);}catch(Exception ignored){}}
                prefs.edit().putString(schoolDayKey(day),out.toString()).apply();showPage("schedule");
            }).setNegativeButton("Отмена",null).show();
    }
    private void showBellEditor() {
        JSONArray saved=getSchoolBells();LinearLayout form=new LinearLayout(this);form.setOrientation(1);form.setPadding(dp(8),dp(4),dp(8),dp(4));EditText[] fields=new EditText[8];
        for(int i=0;i<8;i++){TextView label=text("ЗВОНОК "+(i+1),11,GOLD,true);label.setGravity(Gravity.LEFT);form.addView(label);
            fields[i]=new EditText(this);fields[i].setSingleLine(true);fields[i].setTextColor(LIGHT);fields[i].setHintTextColor(0xff8e9db2);fields[i].setHint("Например, 8:00–8:40");fields[i].setText(saved.optString(i,i<8?DEFAULT_BELLS[i]:""));form.addView(fields[i],new LinearLayout.LayoutParams(-1,dp(46)));}
        ScrollView sc=new ScrollView(this);sc.addView(form);
        new AlertDialog.Builder(this,R.style.PopaDialogTheme).setTitle("Настроить звонки").setView(sc)
            .setPositiveButton("Сохранить",(d,w)->{
                JSONArray out=new JSONArray();
                for(int i=0;i<8;i++){String value=fields[i].getText().toString().trim();
                    if(!value.isEmpty()&&!value.matches("\\d{1,2}:\\d{2}\\s*[–-]\\s*\\d{1,2}:\\d{2}")){showPopaToast("Проверь формат времени: 8:00–8:40");return;}out.put(value);}
                prefs.edit().putString(schoolBellsKey(),out.toString()).apply();showPage("bells");
            }).setNegativeButton("Отмена",null).show();
    }

    private void buildSchedulePage(int selectedDay) {
        ensureSchoolDefaults();
        java.util.Calendar now=java.util.Calendar.getInstance();
        int today=now.get(java.util.Calendar.DAY_OF_WEEK)-2;if(today<0||today>4)today=0;
        final int day=selectedDay>=0?selectedDay:today;
        JSONArray lessons=getSchoolDay(day), bells=getSchoolBells();
        int minuteNow=now.get(java.util.Calendar.HOUR_OF_DAY)*60+now.get(java.util.Calendar.MINUTE);
        int currentLesson=-1,nextLesson=-1;
        if(day==today)for(int i=0;i<8;i++){
            JSONObject o=lessons.optJSONObject(i);String subject=o==null?"":o.optString("subject","");
            String range=bellAt(i);if(subject.trim().isEmpty()||range.isEmpty())continue;
            try{int st=clockMinutes(bellStart(range)),en=clockMinutes(bellEnd(range));
                if(minuteNow>=st&&minuteNow<en)currentLesson=i+1;
                if(minuteNow<st&&nextLesson<0)nextLesson=i+1;
            }catch(Exception ignored){}
        }
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(3),dp(5),dp(3),dp(18));scroll.addView(body);pageContent.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        addPageHeader("РАСПИСАНИЕ","Твоя учебная неделя · можно настроить под себя");
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(15),dp(13),dp(15),dp(13));hero.setBackground(tile(0xff1c2a42,16));
        hero.addView(text("РАСПИСАНИЕ УРОКОВ",11,GOLD,true));
        TextView dayTitle=text(SCHOOL_DAYS[day],21,LIGHT,true);dayTitle.setPadding(0,dp(5),0,dp(3));hero.addView(dayTitle);
        hero.addView(text(day==today?"Сегодня · твои уроки и кабинеты":"План уроков на выбранный день",11,0xffc2cdbf,false));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.setMargins(0,0,0,dp(12));body.addView(hero,hp);
        LinearLayout tabs=new LinearLayout(this);String[] codes={"ПН","ВТ","СР","ЧТ","ПТ"};
        for(int i=0;i<5;i++){final int index=i;LinearLayout tab=new LinearLayout(this);tab.setGravity(Gravity.CENTER);tab.setOrientation(1);tab.setBackground(tile(i==day?GOLD:0xff1b2638,11));tab.addView(text(codes[i],13,i==day?INK:LIGHT,true));tab.addView(text(i==today?"●":" ",7,i==day?INK:GOLD,true));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(2),0,dp(2),dp(10));tabs.addView(tab,lp);tab.setOnClickListener(v->buildSchedulePage(index));}
        body.addView(tabs);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(0);
        TextView edit=text("✎  ИЗМЕНИТЬ УРОКИ",11,INK,true);edit.setBackground(tile(GOLD,11));edit.setPadding(dp(8),dp(12),dp(8),dp(12));actions.addView(edit,new LinearLayout.LayoutParams(0,dp(46),1));edit.setOnClickListener(v->showScheduleEditor(day));
        TextView editBells=text("⏱  ЗВОНКИ",11,LIGHT,true);editBells.setBackground(tile(0xff263650,11));editBells.setPadding(dp(8),dp(12),dp(8),dp(12));LinearLayout.LayoutParams eb=new LinearLayout.LayoutParams(0,dp(46),1);eb.setMargins(dp(6),0,0,0);actions.addView(editBells,eb);editBells.setOnClickListener(v->showBellEditor());body.addView(actions);
        if(day==today&&currentLesson>0){TextView st=text("●  СЕЙЧАС ИДЁТ УРОК №"+currentLesson,12,INK,true);st.setBackground(tile(0xff83afff,12));st.setPadding(dp(12),dp(11),dp(12),dp(11));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(9),0,dp(8));body.addView(st,p);}
        else if(day==today&&nextLesson>0){TextView st=text("↗  СЛЕДУЮЩИЙ УРОК · №"+nextLesson,12,INK,true);st.setBackground(tile(GOLD,12));st.setPadding(dp(12),dp(11),dp(12),dp(11));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(9),0,dp(8));body.addView(st,p);}
        TextView heading=text("УРОКИ ДНЯ",13,GOLD,true);heading.setGravity(Gravity.LEFT);heading.setPadding(0,dp(13),0,dp(7));body.addView(heading);
        for(int i=0;i<8;i++){
            JSONObject item=lessons.optJSONObject(i);String subject=item==null?"":item.optString("subject","").trim();if(subject.isEmpty())continue;
            String room=item.optString("room","").trim();String roomText=room.isEmpty()?"":room.equals("—")?"Без кабинета":room.toLowerCase(Locale.ROOT).contains("библиотека")?room:"Кабинет "+room;
            boolean active=day==today&&currentLesson==i+1,upcoming=day==today&&nextLesson==i+1;
            LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(11),dp(10),dp(10),dp(10));card.setBackground(tile(active?0xff263c5a:0xff1b2638,13));
            TextView number=text(String.format(Locale.getDefault(),"%02d",i+1),18,active?0xffe6efff:GOLD,true);number.setBackground(tile(active?0xff3a5c8a:DARK,10));card.addView(number,new LinearLayout.LayoutParams(dp(43),dp(45)));
            LinearLayout info=new LinearLayout(this);info.setOrientation(1);info.setPadding(dp(11),0,0,0);
            TextView name=text(subject,14,LIGHT,true);name.setGravity(Gravity.LEFT);info.addView(name);
            String time=bellAt(i);TextView detail=text(time+(roomText.isEmpty()?"":"   ·   "+roomText),11,0xffaebdd0,false);detail.setGravity(Gravity.LEFT);detail.setPadding(0,dp(3),0,0);info.addView(detail);
            card.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            if(active||upcoming)card.addView(text(active?"СЕЙЧАС":"ДАЛЕЕ",8,active?0xffe6efff:GOLD,true));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,0,0,dp(7));body.addView(card,cp);
        }
        TextView bellHead=text("⏱  РАСПИСАНИЕ ЗВОНКОВ",14,GOLD,true);bellHead.setGravity(Gravity.LEFT);bellHead.setPadding(dp(2),dp(13),dp(2),dp(8));body.addView(bellHead);
        LinearLayout bellCard=new LinearLayout(this);bellCard.setOrientation(1);bellCard.setPadding(dp(11),dp(5),dp(11),dp(5));bellCard.setBackground(tile(0xff1c2a42,14));body.addView(bellCard);
        for(int i=0;i<8;i++){String time=bellAt(i);if(time.isEmpty())continue;LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(3),dp(7),dp(3),dp(7));row.addView(text("УРОК "+(i+1),11,0xffc2cdbf,true),new LinearLayout.LayoutParams(0,-2,1));row.addView(text(time,12,LIGHT,true));bellCard.addView(row);if(i<7){View line=new View(this);line.setBackgroundColor(0xff40516d);bellCard.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}}
    }


    
    private void buildBellPage() {
        ensureSchoolDefaults();
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(3),dp(5),dp(3),dp(8));pageContent.addView(root,new LinearLayout.LayoutParams(-1,-1));
        addPageHeader("ЗВОНКИ","Твой график · обратный отсчёт и прогресс дня");
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setGravity(Gravity.CENTER);hero.setPadding(dp(16),dp(18),dp(16),dp(18));hero.setBackground(tile(0xff1c2a42,17));
        hero.addView(text("ДО БЛИЖАЙШЕГО ЗВОНКА",11,GOLD,true));bellCountdownText=text("--:--:--",36,LIGHT,true);bellStatusText=text("Определяем статус...",14,0xffc2cdbf,true);bellPassedText=text("Прошло уроков: 0",13,GOLD,true);
        hero.addView(bellCountdownText);hero.addView(bellStatusText);hero.addView(bellPassedText);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.setMargins(0,0,0,dp(12));root.addView(hero,hp);
        TextView edit=text("✎  НАСТРОИТЬ РАСПИСАНИЕ ЗВОНКОВ",11,INK,true);edit.setBackground(tile(GOLD,12));edit.setPadding(dp(12),dp(13),dp(12),dp(13));root.addView(edit,new LinearLayout.LayoutParams(-1,dp(48)));edit.setOnClickListener(v->showBellEditor());
        TextView heading=text("ЗВОНКИ НА СЕГОДНЯ",13,GOLD,true);heading.setGravity(Gravity.LEFT);heading.setPadding(dp(3),dp(13),0,dp(8));root.addView(heading);
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(11),dp(5),dp(11),dp(5));card.setBackground(tile(0xff1b2638,14));root.addView(card,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<8;i++){String time=bellAt(i);if(time.isEmpty())continue;LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(5),dp(9),dp(5),dp(9));TextView number=text(String.format(Locale.getDefault(),"%02d",i+1),15,GOLD,true);number.setBackground(tile(DARK,8));row.addView(number,new LinearLayout.LayoutParams(dp(40),dp(38)));TextView t=text(time,14,LIGHT,true);t.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);t.setPadding(dp(12),0,0,0);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));row.addView(text("УРОК",9,0xffaebdd0,true));card.addView(row);}
        TextView note=text("Счётчик обновляется каждую секунду. Изменения звонков автоматически учитываются в расписании.",10,0xffaebdd0,false);note.setGravity(Gravity.LEFT);note.setPadding(dp(4),dp(10),0,0);root.addView(note);
        updateBellStatus();mainHandler.postDelayed(bellTicker,1000);
    }


    private int clockMinutes(String value) {
        String[] parts = value.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    private String countdown(long seconds) {
        if (seconds < 0) seconds = 0;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
            seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }

    private int countLessons(String[] subjects) {
        int count = 0;
        for (String subject : subjects) if (subject != null && !subject.trim().isEmpty()) count++;
        return count;
    }

    
    private void updateBellStatus() {
        if(bellCountdownText==null||bellStatusText==null||bellPassedText==null)return;
        java.util.Calendar now=java.util.Calendar.getInstance();int weekday=now.get(java.util.Calendar.DAY_OF_WEEK)-2;
        if(weekday<0||weekday>4){bellStatusText.setText("Сегодня выходной");bellCountdownText.setText("—");bellPassedText.setText("Учебных уроков прошло: —");return;}
        JSONArray lessons=getSchoolDay(weekday);int minute=now.get(java.util.Calendar.HOUR_OF_DAY)*60+now.get(java.util.Calendar.MINUTE),second=now.get(java.util.Calendar.SECOND);
        int current=-1,next=-1,passed=0,total=0;
        for(int i=0;i<8;i++){JSONObject o=lessons.optJSONObject(i);boolean has=o!=null&&!o.optString("subject","").trim().isEmpty();if(!has)continue;total++;String range=bellAt(i);try{int st=clockMinutes(bellStart(range)),en=clockMinutes(bellEnd(range));if(minute>=en)passed++;if(minute>=st&&minute<en)current=i;if(minute<st&&next<0)next=i;}catch(Exception ignored){}}
        bellPassedText.setText("Уроков уже прошло: "+passed+" из "+total);
        int target;
        if(current>=0){target=clockMinutes(bellEnd(bellAt(current)));bellStatusText.setText("Идёт урок №"+(current+1)+" · до конца урока");}
        else if(next>=0){target=clockMinutes(bellStart(bellAt(next)));bellStatusText.setText("Перемена · следующий урок №"+(next+1));}
        else{bellCountdownText.setText("00:00:00");bellStatusText.setText("Уроки на сегодня закончились");return;}
        bellCountdownText.setText(countdown(Math.max(0,(target-minute)*60L-second)));
    }


    private void buildReferencePage() {
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(4),dp(5),dp(4),dp(8));pageContent.addView(root,new LinearLayout.LayoutParams(-1,-1));
        addPageHeader("СПРАВОЧНИК ФОРМУЛ","Алгебра · геометрия · тригонометрия");
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Найти формулу или тему");search.setTextColor(LIGHT);search.setHintTextColor(0xff8e9db2);search.setBackground(tile(DARK,10));root.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
        ScrollView sc=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(1);sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        String[][] rows={{"Алгебра","Квадрат суммы","(a+b)² = a²+2ab+b²","Разность квадратов","a²−b² = (a−b)(a+b)","Дискриминант","D = b²−4ac"},{"Геометрия","Площадь треугольника","S = ah/2","Теорема Пифагора","a²+b²=c²","Площадь круга","S = πr²","Длина окружности","C = 2πr"},{"Тригонометрия","Основное тождество","sin²x+cos²x=1","Тангенс","tg x = sin x / cos x"},{"Производные","Степенная функция","(xⁿ)'=nxⁿ⁻¹","Синус","(sin x)'=cos x","Косинус","(cos x)'=−sin x"}};
        Runnable draw=()->{list.removeAllViews();String q=search.getText().toString().toLowerCase(Locale.ROOT);for(String[] group:rows){boolean header=false;for(int n=1;n+1<group.length;n+=2){String title=group[n],formula=group[n+1];if(!q.isEmpty()&&!group[0].toLowerCase(Locale.ROOT).contains(q)&&!title.toLowerCase(Locale.ROOT).contains(q)&&!formula.toLowerCase(Locale.ROOT).contains(q))continue;if(!header){TextView h=text(group[0].toUpperCase(Locale.ROOT),12,GOLD,true);h.setGravity(Gravity.LEFT);h.setPadding(0,dp(12),0,dp(5));list.addView(h);header=true;}LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(12),dp(9),dp(12),dp(9));card.setBackground(tile(0xff1b2638,10));TextView t=text(title,14,LIGHT,true);t.setGravity(Gravity.LEFT);TextView f=text(formula,17,GOLD,true);f.setGravity(Gravity.LEFT);card.addView(t);card.addView(f);card.setOnClickListener(v->startMode("Объясни формулу "+title+": "+formula+". Покажи пример применения и решение по шагам."));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(2),0,dp(5));list.addView(card,lp);}}};
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence a,int st,int c,int af){}public void onTextChanged(CharSequence a,int st,int before,int count){draw.run();}public void afterTextChanged(android.text.Editable e){}});draw.run();
    }
    private void buildPlannerPage(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(4),dp(5),dp(4),dp(8));pageContent.addView(root,new LinearLayout.LayoutParams(-1,-1));addPageHeader("УЧЕБНЫЙ ПЛАНЕР","Домашние задания · оценки · заметки · напоминания");
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(0);root.addView(actions);
        addPlannerButton(actions,"＋ Задание","tasks");addPlannerButton(actions,"★ Оценка","grades");addPlannerButton(actions,"✎ Заметка","notes");
        TextView hint=text("Указывай срок или дату прямо в записи — они сохраняются на этом устройстве.",11,0xffc1cde0,false);hint.setGravity(Gravity.LEFT);hint.setPadding(0,dp(8),0,dp(8));root.addView(hint);
        ScrollView sc=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(1);sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        String[] keys={"tasks","grades","notes"};String[] titles={"ДОМАШНИЕ ЗАДАНИЯ И СРОКИ","ОЦЕНКИ","ЗАМЕТКИ И НАПОМИНАНИЯ"};
        for(int k=0;k<keys.length;k++){TextView h=text(titles[k],12,GOLD,true);h.setGravity(Gravity.LEFT);h.setPadding(0,dp(12),0,dp(5));list.addView(h);JSONArray a;try{a=new JSONArray(prefs.getString("planner_"+keys[k],"[]"));}catch(Exception e){a=new JSONArray();}if(a.length()==0){TextView empty=text("Пока нет записей.",12,0xffaebdd0,false);empty.setGravity(Gravity.LEFT);list.addView(empty);}for(int i=0;i<a.length();i++){TextView item=text("•  "+a.optString(i),13,LIGHT,false);item.setGravity(Gravity.LEFT);item.setPadding(dp(12),dp(10),dp(12),dp(10));item.setBackground(tile(0xff1b2638,10));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(5));list.addView(item,lp);}}
    }
    private void addPlannerButton(LinearLayout row,String label,String key){TextView b=text(label,11,INK,true);b.setBackground(tile(GOLD,9));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(2),0,dp(2),0);row.addView(b,lp);b.setOnClickListener(v->{LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(dp(12),dp(4),dp(12),0);EditText title=new EditText(this);title.setHint(key.equals("tasks")?"Предмет и задание":key.equals("grades")?"Предмет и оценка":"Заметка или напоминание");title.setTextColor(LIGHT);fields.addView(title);EditText date=new EditText(this);date.setHint("Срок / дата / время (необязательно)");date.setTextColor(LIGHT);fields.addView(date);new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle(label).setView(fields).setPositiveButton("Сохранить",(d,w)->{String value=title.getText().toString().trim();if(value.isEmpty())return;String when=date.getText().toString().trim();if(!when.isEmpty()) schedulePlannerReminder(value,when);try{JSONArray a=new JSONArray(prefs.getString("planner_"+key,"[]"));a.put(when.isEmpty()?value:value+" · "+when);prefs.edit().putString("planner_"+key,a.toString()).apply();showPage("planner");}catch(Exception ignored){}}).setNegativeButton("Отмена",null).show();});}

    private void schedulePlannerReminder(String title,String dateText){
        try{
            java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.getDefault());
            format.setLenient(false);java.util.Date date=format.parse(dateText);
            if(date==null||date.getTime()<=System.currentTimeMillis()){showPopaToast("Для напоминания укажи будущую дату: дд.мм.гггг чч:мм");return;}
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},704);showPopaToast("Разреши уведомления, чтобы получать напоминания.");}
            Intent intent=new Intent(this,ReminderReceiver.class);intent.putExtra("title",title);intent.putExtra("date",dateText);
            int requestCode=Math.abs((title+dateText).hashCode());
            PendingIntent pending=PendingIntent.getBroadcast(this,requestCode,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            AlarmManager alarm=(AlarmManager)getSystemService(ALARM_SERVICE);if(alarm!=null)alarm.set(AlarmManager.RTC_WAKEUP,date.getTime(),pending);
            showPopaToast("Напоминание запланировано на "+dateText);
        }catch(Exception e){showPopaToast("Формат даты: дд.мм.гггг чч:мм");}
    }

    private void buildBottomNav() {
        bottomNav.removeAllViews();
        addNavItem("⌂", "Главная", "home");
        addNavItem("＋", "Кальк.", "calculator");
        addNavItem("✦", "ИИ", "chat");
        addNavItem("▤", "Учёба", "study");
        addNavItem("⋯", "Ещё", "more");
    }

    private void addNavItem(String glyph, String label, String page) {
        boolean selected = activePage.equals(page)
            || (page.equals("study") && (activePage.equals("schedule") || activePage.equals("bells")
                || activePage.equals("graphs") || activePage.equals("tools") || activePage.equals("reference")
                || activePage.equals("planner") || activePage.equals("algebra") || activePage.equals("geometry")))
            || (page.equals("more") && (activePage.equals("history") || activePage.equals("stats")
                || activePage.equals("account") || activePage.equals("admin")));
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        TextView icon = text(glyph, 20, selected ? GOLD : 0xffaebdd0, true);
        TextView name = text(label, 9, selected ? GOLD : 0xffaebdd0, selected);
        item.addView(icon);
        item.addView(name);
        item.setOnClickListener(v -> {
            if (page.equals("chat")) openChat(null);
            else if (page.equals("study")) showPage("study");
            else if (page.equals("more")) showPage("more");
            else showPage(page);
        });
        bottomNav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private void buildKeys() {
        keys.removeAllViews();
        if (scientific) {
            addRow(new String[]{"sin","cos","tan","√"});
            addRow(new String[]{"ln","log","10ˣ","π"});
            addRow(new String[]{"x²","x³","∛","!"});
            addRow(new String[]{"1/x","|x|","e","^"});
        }
        addRow(new String[]{"AC","+/-","%","÷"});
        addRow(new String[]{"7","8","9","×"});
        addRow(new String[]{"4","5","6","−"});
        addRow(new String[]{"1","2","3","+"});
        addRow(new String[]{"0",".","="});
    }

    private void addRow(String[] labels) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String s : labels) {
            TextView key = text(s, s.length() > 2 ? 16 : 23, LIGHT, true);
            boolean function = !s.matches("[0-9.]") && !s.matches("[÷×−+=]") && !s.equals("^");
            boolean operation = s.matches("[÷×−+=]") || s.equals("^");
            int color = operation ? GOLD : (function ? LIGHT : DARK);
            key.setTextColor(function ? INK : (operation ? INK : LIGHT));
            key.setBackground(tile(color, 5));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(58), s.equals("0") ? 2 : 1);
            p.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(key, p);
            key.setOnClickListener(v -> press(s));
        }
        keys.addView(row);
    }

    private void show() {
        display.setText(current);
        expression.setText(operator.isEmpty() ? "" : stored + " " + operator);
    }

    private void press(String s) {
        try {
            if (s.matches("[0-9]")) {
                if (fresh || current.equals("0")) current = s; else current += s;
                fresh = false;
            } else if (s.equals(".")) {
                if (fresh) { current = "0."; fresh = false; }
                else if (!current.contains(".")) current += ".";
            } else if (s.equals("AC")) {
                current = "0"; stored = ""; operator = ""; fresh = true;
            } else if (s.equals("+/-")) {
                if (!current.equals("0")) current = current.startsWith("-") ? current.substring(1) : "-" + current;
            } else if (s.equals("%")) {
                current = fmt(val() / 100); fresh = true;
            } else if (s.equals("π")) {
                current = fmt(Math.PI); fresh = true;
            } else if (s.equals("e")) {
                current = fmt(Math.E); fresh = true;
            } else if (s.equals("∛")) {
                current = fmt(Math.cbrt(val())); fresh = true;
            } else if (s.equals("x³")) {
                current = fmt(val() * val() * val()); fresh = true;
            } else if (s.equals("1/x")) {
                current = fmt(1.0 / val()); fresh = true;
            } else if (s.equals("|x|")) {
                current = fmt(Math.abs(val())); fresh = true;
            } else if (s.equals("!")) {
                double n = val(); if (n < 0 || n > 170 || n != Math.floor(n)) throw new Exception("Факториал доступен для целых чисел от 0 до 170.");
                double f = 1; for (int i = 2; i <= (int)n; i++) f *= i; current = fmt(f); fresh = true;
            } else if (s.equals("10ˣ")) {
                current = fmt(Math.pow(10, val())); fresh = true;
            } else if (s.equals("√")) {
                current = fmt(Math.sqrt(val())); fresh = true;
            } else if (s.equals("x²")) {
                current = fmt(val() * val()); fresh = true;
            } else if (s.equals("sin")) {
                current = fmt(Math.sin(Math.toRadians(val()))); fresh = true;
            } else if (s.equals("cos")) {
                current = fmt(Math.cos(Math.toRadians(val()))); fresh = true;
            } else if (s.equals("tan")) {
                current = fmt(Math.tan(Math.toRadians(val()))); fresh = true;
            } else if (s.equals("asin")) {
                current = fmt(Math.toDegrees(Math.asin(val()))); fresh = true;
            } else if (s.equals("acos")) {
                current = fmt(Math.toDegrees(Math.acos(val()))); fresh = true;
            } else if (s.equals("atan")) {
                current = fmt(Math.toDegrees(Math.atan(val()))); fresh = true;
            } else if (s.equals("ln")) {
                current = fmt(Math.log(val())); fresh = true;
            } else if (s.equals("log")) {
                current = fmt(Math.log10(val())); fresh = true;
            } else if (s.equals("=")) {
                if (!operator.isEmpty()) {
                    double a = Double.parseDouble(stored), b = val(), r = b;
                    switch (operator) {
                        case "+": r = a + b; break;
                        case "−": r = a - b; break;
                        case "×": r = a * b; break;
                        case "÷": r = a / b; break;
                        case "^": r = Math.pow(a, b); break;
                    }
                    String completed = stored + " " + operator + " " + current + " = " + fmt(r);
                    current = fmt(r); operator = ""; stored = ""; fresh = true;
                    rememberCalculation(completed);
                }
            } else if (s.matches("[+−×÷^]")) {
                stored = current; operator = s; fresh = true;
            }
            show();
        } catch (Exception e) {
            current = "Ошибка"; stored = ""; operator = ""; fresh = true; show();
        }
    }

    private double val() { return Double.parseDouble(current.replace(" ", "")); }

    private String fmt(double x) {
        if (Double.isNaN(x) || Double.isInfinite(x)) return "Ошибка";
        if (x == (long)x) return String.format(Locale.US, "%,d", (long)x).replace(",", " ");
        return String.format(Locale.US, "%.8f", x).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private void choosePhoto() {
        Dialog dialog=new Dialog(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(22),dp(20),dp(22),dp(18));panel.setBackground(tile(0xff1d1d1d,28));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleBox=new LinearLayout(this);titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title=text("Решить по фото",21,LIGHT,true);title.setGravity(Gravity.LEFT);
        TextView subtitle=text("Выбери, откуда загрузить задание",12,0xff9d9d9d,false);subtitle.setGravity(Gravity.LEFT);
        titleBox.addView(title);titleBox.addView(subtitle);top.addView(titleBox,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("×",28,0xffaaaaaa,false);close.setOnClickListener(v->dialog.dismiss());top.addView(close,new LinearLayout.LayoutParams(dp(36),dp(36)));panel.addView(top);
        TextView art=text("🤖",52,LIGHT,true);art.setBackground(tile(0xff292929,24));LinearLayout.LayoutParams artLp=new LinearLayout.LayoutParams(dp(104),dp(104));artLp.gravity=Gravity.CENTER_HORIZONTAL;artLp.setMargins(0,dp(18),0,dp(18));panel.addView(art,artLp);
        art.animate().scaleX(1.07f).scaleY(1.07f).setDuration(850).withEndAction(() -> art.animate().scaleX(1f).scaleY(1f).setDuration(850).withEndAction(() -> { if (art.getParent()!=null) art.animate().scaleX(1.07f).scaleY(1.07f).setDuration(850).start(); }).start()).start();
        addPhotoChoice(panel,"▣","Сделать фото","Открыть камеру",()->{dialog.dismiss();takePhoto();});
        addPhotoChoice(panel,"▧","Выбрать из галереи","Загрузить изображение",()->{dialog.dismiss();chooseFromGallery();});
        TextView cancel=text("Отмена",13,0xffbdbdbd,true);cancel.setGravity(Gravity.CENTER);cancel.setBackground(tile(0xff292929,18));LinearLayout.LayoutParams cancelLp=new LinearLayout.LayoutParams(-1,dp(48));cancelLp.setMargins(0,dp(8),0,0);panel.addView(cancel,cancelLp);cancel.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(panel);dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.9f),-2);}
        panel.setAlpha(0f);panel.setTranslationY(dp(20));panel.animate().alpha(1f).translationY(0).setDuration(280).start();
    }

    private void addPhotoChoice(LinearLayout panel,String glyph,String title,String subtitle,Runnable action) {
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(11),dp(14),dp(11));row.setBackground(tile(0xff292929,18));
        TextView icon=text(glyph,23,GOLD,true);icon.setBackground(tile(0xff383838,16));row.addView(icon,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);labels.setPadding(dp(12),0,0,0);
        TextView name=text(title,14,LIGHT,true);name.setGravity(Gravity.LEFT);TextView desc=text(subtitle,11,0xff999999,false);desc.setGravity(Gravity.LEFT);
        labels.addView(name);labels.addView(desc);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.addView(text("›",27,0xffaaaaaa,false));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(9));panel.addView(row,lp);
        row.setOnClickListener(v->action.run());row.setAlpha(0f);row.setTranslationY(dp(10));row.animate().alpha(1f).translationY(0).setStartDelay(panel.getChildCount()*45L).setDuration(230).start();
    }

    private void chooseFromGallery() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, "Выбери фото с примером"), 41);
    }

    private void takePhoto() {
        try {
            File directory = new File(getCacheDir(), "camera");
            if (!directory.exists() && !directory.mkdirs()) {
                throw new Exception("Не удалось подготовить место для фотографии.");
            }
            File photoFile = new File(directory, "math-example-" + System.currentTimeMillis() + ".jpg");
            cameraPhotoUri = FileProvider.getUriForFile(
                this, getPackageName() + ".fileprovider", photoFile
            );

            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraPhotoUri);
            intent.setClipData(ClipData.newRawUri("camera-photo", cameraPhotoUri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (intent.resolveActivity(getPackageManager()) == null) {
                throw new Exception("На устройстве не найдено приложение камеры.");
            }
            startActivityForResult(intent, 42);
        } catch (Exception e) {
            showStyledMessage("Не удалось открыть камеру", e.getMessage() == null ? "Попробуй выбрать фото из галереи." : e.getMessage());
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) return;

        if (requestCode == 41 && data != null && data.getData() != null) {
            selectedPhoto = data.getData();
        } else if (requestCode == 42 && cameraPhotoUri != null) {
            selectedPhoto = cameraPhotoUri;
        } else {
            return;
        }

        if (SOLVER_URL.contains("YOUR-WORKER")) {
            new AlertDialog.Builder(this, R.style.PopaDialogTheme)
                .setTitle("Остался один шаг")
                .setMessage("Фото готово. Чтобы ИИ смог решить пример, сначала нужно настроить сервер.")
                .setPositiveButton("Понятно", null)
                .show();
            return;
        }
        solvePhoto(selectedPhoto);
    }

    private void addHistory(String role, String content) {
        try {
            JSONObject item = new JSONObject();
            item.put("role", role);
            item.put("content", content);
            chatHistory.add(item);
            while (chatHistory.size() > 12) chatHistory.remove(0);
            saveChatHistory();
        } catch (Exception ignored) { }
    }

    private void loadSavedData() {
        try {
            JSONArray saved = new JSONArray(prefs.getString("chat_history", "[]"));
            for (int i=0;i<saved.length();i++) chatHistory.add(saved.getJSONObject(i));
            JSONArray calcs = new JSONArray(prefs.getString("calc_history", "[]"));
            for (int i=0;i<calcs.length();i++) calculationHistory.add(calcs.getString(i));
        } catch(Exception ignored) {}
    }
    private void saveChatHistory() { prefs.edit().putString("chat_history", new JSONArray(chatHistory).toString()).apply(); }
    private void rememberCalculation(String line) {
        calculationHistory.add(0,line);
        while(calculationHistory.size()>100) calculationHistory.remove(calculationHistory.size()-1);
        prefs.edit().putString("calc_history",new JSONArray(calculationHistory).toString()).apply();
    }
    private void showTools() {
        final AlertDialog dialog = new AlertDialog.Builder(this, R.style.PopaDialogTheme).create();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(16));
        content.setBackground(tile(0xff111a29, 24));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView emblem = text("♜", 25, GOLD, true);
        emblem.setBackground(tile(0xff26344d, 14));
        top.addView(emblem, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        TextView heading = text("ИНСТРУМЕНТЫ", 19, LIGHT, true);
        heading.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        TextView caption = text("ТВОЯ УЧЕБНАЯ ПАНЕЛЬ", 10, GOLD, true);
        caption.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        caption.setLetterSpacing(0.12f);
        titles.addView(heading);
        titles.addView(caption);
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(top);

        TextView intro = text("Выбери режим — ПОПА ИИ подстроит помощь под задачу.", 12, 0xffaebdd0, false);
        intro.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        intro.setPadding(0, dp(14), 0, dp(12));
        content.addView(intro);

        addToolSection(content, "ОБУЧЕНИЕ И ПОМОЩЬ");
        addToolGridRow(content,
            new String[]{"✓", "Проверка решения", "Поиск ошибок и разбор", "📐", "Геометрия", "Дано, формулы и доказательства"},
            new Runnable[]{
                () -> startMode("ПРОВЕРКА РЕШЕНИЯ: независимо проверь моё решение, найди ошибки, объясни исправления и покажи правильный ход. Если всё верно, подтверди и обоснуй."),
                () -> startMode("ПОМОЩНИК ПО ГЕОМЕТРИИ: выписывай дано и найти, подбирай теоремы и формулы, объясняй каждый шаг и проверяй единицы измерения.")
            }, dialog);
        addToolGridRow(content,
            new String[]{"🎓", "Репетитор", "Объяснения простыми шагами", "📈", "Графики", "Построение функции от x"},
            new Runnable[]{
                () -> startMode("РЕЖИМ РЕПЕТИТОРА: объясняй простыми словами и небольшими шагами, сначала идею и обозначения, затем пример и короткое закрепление. Не пропускай вычисления."),
                () -> showGraphDialog()
            }, dialog);
        addToolSection(content, "МОИ ДАННЫЕ");
        addToolGridRow(content,
            new String[]{"◷", "История", "Предыдущие вычисления", "▥", "Статистика", "Счётчик активности"},
            new Runnable[]{() -> showCalculationHistory(), () -> showStatistics()}, dialog);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        dialog.setView(scroll);
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "ЗАКРЫТЬ", (d, w) -> d.dismiss());
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(GOLD);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setAllCaps(false);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(tile(0xff111a29, 24));
                dialog.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels - dp(28),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(100), dp(650)));
            }
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(tile(0xff111a29, 24));
            dialog.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels - dp(28),
                Math.min(getResources().getDisplayMetrics().heightPixels - dp(100), dp(650)));
        }
    }

    private void addToolSection(LinearLayout parent, String label) {
        TextView section = text(label, 10, GOLD, true);
        section.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        section.setLetterSpacing(0.13f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(28));
        lp.setMargins(dp(1), dp(7), 0, dp(7));
        parent.addView(section, lp);
    }

    private void addToolGridRow(LinearLayout parent, String[] data, Runnable[] actions, AlertDialog dialog) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 2; i++) {
            final Runnable action = actions[i];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.LEFT);
            card.setPadding(dp(13), dp(13), dp(10), dp(12));
            card.setBackground(tile(0xff202c42, 16));

            TextView icon = text(data[i * 3], 24, GOLD, true);
            icon.setBackground(tile(0xff2a3b58, 12));
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(43), dp(43));
            iconLp.setMargins(0, 0, 0, dp(10));
            card.addView(icon, iconLp);

            TextView name = text(data[i * 3 + 1], 14, LIGHT, true);
            name.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            card.addView(name, new LinearLayout.LayoutParams(-1, dp(24)));

            TextView detail = text(data[i * 3 + 2], 11, 0xffaebdd0, false);
            detail.setGravity(Gravity.LEFT | Gravity.TOP);
            detail.setMaxLines(2);
            LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, dp(34));
            detailLp.setMargins(0, dp(3), 0, 0);
            card.addView(detail, detailLp);

            card.setOnClickListener(v -> {
                dialog.dismiss();
                action.run();
            });
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, dp(132), 1);
            if (i == 0) cardLp.setMargins(0, 0, dp(6), 0);
            else cardLp.setMargins(dp(6), 0, 0, 0);
            row.addView(card, cardLp);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.setMargins(0, 0, 0, dp(5));
        parent.addView(row, rowLp);
    }

    private void startMode(String prompt) {
        openChat(null);
        appendChatMessage("user", prompt);
        sendChatMessage(prompt);
    }
    private void showCalculationHistory() {
        if(calculationHistory.isEmpty()){new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("История").setMessage("Пока нет сохранённых вычислений.").setPositiveButton("ОК",null).show();return;}
        String[] items=calculationHistory.toArray(new String[0]);
        new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("История вычислений").setItems(items,(d,w)->{
            String v=items[w];int eq=v.lastIndexOf(" = ");if(eq>=0){current=v.substring(eq+3);fresh=true;show();}
        }).setNeutralButton("Очистить",(d,w)->{calculationHistory.clear();prefs.edit().remove("calc_history").apply();}).setNegativeButton("Закрыть",null).show();
    }
    private void showStatistics() {
        String msg="Вычислений: "+calculationHistory.size()+"\nСообщений чата: "+chatHistory.size()+"\nНаучный режим: "+(scientific?"включён":"выключен");
        new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("Статистика").setMessage(msg).setPositiveButton("ОК",null).show();
    }
    private void showGraphDialog() {
        EditText input=new EditText(this);input.setSingleLine(true);input.setTextColor(LIGHT);input.setHintTextColor(0xff8e9db2);
        input.setHint("Например: x^2 или sin(x)");input.setText("x^2");input.setPadding(dp(12),dp(10),dp(12),dp(10));input.setBackground(tile(DARK,8));
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(8));
        TextView note=text("Функция от x. Поддерживаются +, −, ×, ÷, степени, скобки, sin, cos, tan, √, ln и log.",13,LIGHT,false);note.setGravity(Gravity.LEFT);
        box.addView(note);box.addView(input);
        new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("График функции").setView(box).setPositiveButton("Построить",(d,w)->showGraph(input.getText().toString().trim())).setNegativeButton("Отмена",null).show();
    }
    private void showGraph(String formula) {
        final GraphView graph=new GraphView(this,formula);
        new AlertDialog.Builder(this, R.style.PopaDialogTheme).setTitle("y = "+formula).setView(graph).setPositiveButton("Закрыть",null).show();
    }
    private class GraphView extends View {
        String formula; float zoom=1f; final Paint paint=new Paint(3);
        GraphView(Activity a,String f){super(a);formula=f;setBackgroundColor(0xff0d1420);setMinimumHeight(dp(220));}
        void setFormula(String f){formula=f;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;float cx=w/2,cy=h/2,scale=Math.min(w,h)/12f*zoom;            paint.setColor(0xff26344d);paint.setStrokeWidth(1);
            for(int i=-20;i<=20;i++){float x=cx+i*scale,y=cy+i*scale;if(x>=0&&x<=w)c.drawLine(x,0,x,h,paint);if(y>=0&&y<=h)c.drawLine(0,y,w,y,paint);}
            paint.setColor(0xff2a3b58);paint.setStrokeWidth(2);c.drawLine(0,cy,w,cy,paint);c.drawLine(cx,0,cx,h,paint);
            paint.setTextSize(dp(10));for(int i=-5;i<=5;i++){if(i==0)continue;float x=cx+i*scale,y=cy+i*scale;if(x>=0&&x<w)c.drawText(String.valueOf(i),x+2,cy+dp(13),paint);if(y>=0&&y<h)c.drawText(String.valueOf(-i),cx+dp(4),y-2,paint);}
            int[] colors={0xffb17b25,0xff287a9a,0xff8a4c91,0xff43845b};
            String[] functions=formula.split("[;\\n]");
            for(int k=0;k<functions.length;k++){String fn=functions[k].trim();if(fn.isEmpty())continue;paint.setColor(colors[k%colors.length]);paint.setStrokeWidth(dp(2));android.graphics.Path path=new android.graphics.Path();boolean started=false;
                for(int px=0;px<w;px+=2){double x=(px-cx)/scale;try{double y=new ExpressionParser(fn,x).parse();float py=cy-(float)y*scale;if(Double.isNaN(y)||Double.isInfinite(y)||Math.abs(py)>h*4){started=false;continue;}if(!started){path.moveTo(px,py);started=true;}else path.lineTo(px,py);}catch(Exception e){started=false;}}
                c.drawPath(path,paint);
            }
        }
    }
    private static class ExpressionParser {
        final String s;final double x;int pos=0;
        ExpressionParser(String s,double x){this.s=s.replace("×","*").replace("÷","/").replace("−","-").replace("√(","sqrt(");this.x=x;}
        double parse(){double v=expr();skip();if(pos<s.length())throw new IllegalArgumentException();return v;}
        void skip(){while(pos<s.length()&&Character.isWhitespace(s.charAt(pos)))pos++;}
        boolean eat(char c){skip();if(pos<s.length()&&s.charAt(pos)==c){pos++;return true;}return false;}
        double expr(){double v=term();while(true){if(eat('+'))v+=term();else if(eat('-'))v-=term();else return v;}}
        double term(){double v=power();while(true){if(eat('*'))v*=power();else if(eat('/'))v/=power();else return v;}}
        double power(){double v=unary();if(eat('^'))v=Math.pow(v,power());return v;}
        double unary(){if(eat('+'))return unary();if(eat('-'))return -unary();return atom();}
        double atom(){skip();if(eat('(')){double v=expr();if(!eat(')'))throw new IllegalArgumentException();return v;}
            if(pos>=s.length())throw new IllegalArgumentException();if(s.charAt(pos)=='x'||s.charAt(pos)=='X'){pos++;return x;}
            if(Character.isLetter(s.charAt(pos))){int st=pos;while(pos<s.length()&&Character.isLetter(s.charAt(pos)))pos++;String fn=s.substring(st,pos).toLowerCase();double a=atom();
                if(fn.equals("sin"))return Math.sin(Math.toRadians(a));if(fn.equals("cos"))return Math.cos(Math.toRadians(a));if(fn.equals("tan"))return Math.tan(Math.toRadians(a));
                if(fn.equals("sqrt"))return Math.sqrt(a);if(fn.equals("ln"))return Math.log(a);if(fn.equals("log"))return Math.log10(a);throw new IllegalArgumentException();}
            int st=pos;while(pos<s.length()&&(Character.isDigit(s.charAt(pos))||s.charAt(pos)=='.'))pos++;if(st==pos)throw new IllegalArgumentException();return Double.parseDouble(s.substring(st,pos));
        }
    }

    private void openChat(String initialAnswer) {
        if (initialAnswer != null && chatHistory.isEmpty()) {
            addHistory("assistant", initialAnswer);
        }
        showPage("chat");
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    // Преобразует основные команды LaTeX в читаемые математические символы.
    private String formatMathText(String input) {
        if (input == null) return "";
        String s = input.replace("\r", "");
        s = formatFractions(s);
        s = s.replace("\\sqrt{", "√(");
        s = s.replace("\\boxed{", "(");
        s = s.replace("\\text{", "");
        s = s.replace("\\times", "×").replace("\\cdot", "·").replace("\\div", "÷");
        s = s.replace("\\neq", "≠").replace("\\ne", "≠");
        s = s.replace("\\notin", "∉").replace("\\in", "∈").replace("\\ni", "∋");
        s = s.replace("\\subseteq", "⊆").replace("\\supseteq", "⊇");
        s = s.replace("\\subset", "⊂").replace("\\supset", "⊃").replace("\\nsubset", "⊄");
        s = s.replace("\\cup", "∪").replace("\\cap", "∩").replace("\\emptyset", "∅").replace("\\varnothing", "∅");
        s = s.replace("\\forall", "∀").replace("\\exists", "∃").replace("\\land", "∧").replace("\\wedge", "∧");
        s = s.replace("\\lor", "∨").replace("\\vee", "∨").replace("\\neg", "¬").replace("\\oplus", "⊕");
        s = s.replace("\\top", "⊤").replace("\\bot", "⊥").replace("\\iff", "⇔").replace("\\implies", "⇒");
        s = s.replace("\\therefore", "∴").replace("\\propto", "∝").replace("\\equiv", "≡");
        s = s.replace("\\ll", "≪").replace("\\gg", "≫").replace("\\le", "≤").replace("\\ge", "≥");
        s = s.replace("\\sum", "∑").replace("\\prod", "∏").replace("\\int", "∫").replace("\\partial", "∂");
        s = s.replace("\\nabla", "∇").replace("\\Delta", "Δ").replace("\\infty", "∞");
        s = s.replace("\\degree", "°").replace("\\prime", "′").replace("\\cdots", "…").replace("\\ldots", "…");
        s = s.replace("\\permil", "‰").replace("\\langle", "⟨").replace("\\rangle", "⟩");

        s = s.replace("\\leq", "≤").replace("\\geq", "≥");
        s = s.replace("\\Rightarrow", "⇒").replace("\\rightarrow", "→");
        s = s.replace("\\pi", "π").replace("\\approx", "≈");
        s = s.replace("\\%", "%").replace("\\,", " ").replace("\\;", " ");
        s = s.replace("\\left", "").replace("\\right", "");
        s = s.replace("\\(", "").replace("\\)", "");
        s = s.replace("\\[", "").replace("\\]", "");
        s = s.replace("$", "").replace("$", "");
        s = s.replace("\\}", ")").replace("\\{", "(");
        s = s.replace("**", "").replace("__", "");
        s = s.replaceAll("(?m)^\\s*#{1,6}\\s*", "");
        s = s.replaceAll("\\^\\{?2\\}?", "²");
        s = s.replaceAll("\\^\\{?3\\}?", "³");
        return s.trim();
    }

    private String formatFractions(String source) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < source.length()) {
            if (source.startsWith("\\frac", i)) {
                int p = i + 5;
                while (p < source.length() && Character.isWhitespace(source.charAt(p))) p++;
                int nEnd = readBraceEnd(source, p);
                if (nEnd > p) {
                    String numerator = source.substring(p + 1, nEnd);
                    p = nEnd + 1;
                    while (p < source.length() && Character.isWhitespace(source.charAt(p))) p++;
                    int dEnd = readBraceEnd(source, p);
                    if (dEnd > p) {
                        String denominator = source.substring(p + 1, dEnd);
                        out.append("(").append(formatMathText(numerator)).append(")/(")
                           .append(formatMathText(denominator)).append(")");
                        i = dEnd + 1;
                        continue;
                    }
                }
            }
            out.append(source.charAt(i));
            i++;
        }
        return out.toString();
    }

    private int readBraceEnd(String value, int start) {
        if (start >= value.length() || value.charAt(start) != '{') return -1;
        int depth = 0;
        for (int i = start; i < value.length(); i++) {
            if (value.charAt(i) == '{') depth++;
            else if (value.charAt(i) == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    // Рисует дробь вертикально: числитель над чертой, знаменатель под ней.
    private SpannableStringBuilder formatMathSpannable(String input) {
        String source = formatMathText(input);
        SpannableStringBuilder result = new SpannableStringBuilder();
        int i = 0;
        while (i < source.length()) {
            if (source.charAt(i) == '(') {
                int numeratorEnd = matchingParen(source, i);
                if (numeratorEnd > i && numeratorEnd + 2 < source.length()
                        && source.charAt(numeratorEnd + 1) == '/'
                        && source.charAt(numeratorEnd + 2) == '(') {
                    int denominatorStart = numeratorEnd + 2;
                    int denominatorEnd = matchingParen(source, denominatorStart);
                    if (denominatorEnd > denominatorStart) {
                        String numerator = source.substring(i + 1, numeratorEnd);
                        String denominator = source.substring(denominatorStart + 1, denominatorEnd);
                        int spanStart = result.length();
                        result.append('\uFFFC');
                        result.setSpan(new FractionSpan(numerator, denominator),
                                spanStart, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        i = denominatorEnd + 1;
                        continue;
                    }
                }
            }
            result.append(source.charAt(i));
            i++;
        }
        return result;
    }

    private int matchingParen(String value, int start) {
        if (start >= value.length() || value.charAt(start) != '(') return -1;
        int depth = 0;
        for (int i = start; i < value.length(); i++) {
            if (value.charAt(i) == '(') depth++;
            else if (value.charAt(i) == ')') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private static class FractionSpan extends ReplacementSpan {
        private final String numerator;
        private final String denominator;

        FractionSpan(String numerator, String denominator) {
            this.numerator = numerator;
            this.denominator = denominator;
        }

        private Paint fractionPaint(Paint source) {
            Paint p = new Paint(source);
            p.setAntiAlias(true);
            p.setTextSize(source.getTextSize() * 0.82f);
            return p;
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end,
                                     Paint.FontMetricsInt fm) {
            Paint p = fractionPaint(paint);
            float width = Math.max(p.measureText(numerator), p.measureText(denominator));
            float gap = paint.getTextSize() * 0.22f;
            if (fm != null) {
                int height = (int)Math.ceil(p.getTextSize() * 2.0f);
                fm.ascent = -height;
                fm.top = fm.ascent;
                fm.descent = (int)Math.ceil(p.getTextSize() * 0.35f);
                fm.bottom = fm.descent;
            }
            return (int)Math.ceil(width + gap * 2.0f);
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end,
                                   float x, int top, int y, int bottom, Paint paint) {
            Paint p = fractionPaint(paint);
            float width = Math.max(p.measureText(numerator), p.measureText(denominator));
            float center = x + width / 2.0f + paint.getTextSize() * 0.22f;
            float upperBaseline = y - p.getTextSize() * 0.42f;
            float lowerBaseline = y + p.getTextSize() * 0.88f;
            canvas.drawText(numerator, center - p.measureText(numerator) / 2.0f,
                    upperBaseline, p);
            Paint line = new Paint(paint);
            line.setStrokeWidth(Math.max(1.0f, paint.getTextSize() * 0.055f));
            canvas.drawLine(center - width / 2.0f, y + p.getTextSize() * 0.12f,
                    center + width / 2.0f, y + p.getTextSize() * 0.12f, line);
            canvas.drawText(denominator, center - p.measureText(denominator) / 2.0f,
                    lowerBaseline, p);
        }
    }

    private void appendChatMessage(String role, String message) {
        if (chatMessages == null) return;
        boolean user = role.equals("user");
        LinearLayout messageBlock = new LinearLayout(this);
        messageBlock.setOrientation(LinearLayout.VERTICAL);
        messageBlock.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);

        TextView sender = text(user ? "ТЫ" : "✦  ПОПА ИИ", 10,
            user ? 0xffc7a45b : 0xffc1cde0, true);
        sender.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams senderLp = new LinearLayout.LayoutParams(-1, dp(18));
        messageBlock.addView(sender, senderLp);

        TextView bubble = text(user ? message : "", 15, user ? INK : LIGHT, false);
        if (!user) bubble.setText(formatMathSpannable(message));
        bubble.setGravity(Gravity.LEFT);
        bubble.setTypeface(Typeface.create(user ? "sans-serif" : "serif", Typeface.NORMAL));
        bubble.setLineSpacing(dp(3), 1.0f);
        bubble.setPadding(dp(13), dp(11), dp(13), dp(11));
        bubble.setBackground(tile(user ? GOLD : DARK, 10));
        messageBlock.addView(bubble, new LinearLayout.LayoutParams(-1, -2));

        if (!user) {
            TextView copy = text("▣  КОПИРОВАТЬ ТЕКСТ", 11, GOLD, true);
            copy.setGravity(Gravity.CENTER);
            copy.setPadding(dp(10), dp(7), dp(10), dp(7));
            copy.setBackground(tile(0xff26344d, 7));
            copy.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Ответ ПОПА ИИ", message));
                    showPopaToast("Ответ скопирован");
                }
            });
            LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(-2, -2);
            copyLp.setMargins(dp(2), dp(4), 0, 0);
            messageBlock.addView(copy, copyLp);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            user ? (int)(getResources().getDisplayMetrics().widthPixels * 0.78f) : -1,
            -2
        );
        lp.gravity = user ? Gravity.RIGHT : Gravity.LEFT;
        lp.setMargins(0, dp(5), 0, dp(9));
        chatMessages.addView(messageBlock, lp);
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void showTyping() {
        hideTyping();
        if (chatMessages == null) return;
        typingIndicator = text("✦  ПОПА ИИ ПЕЧАТАЕТ...", 11, GOLD, true);
        typingIndicator.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(30));
        lp.setMargins(dp(4), dp(2), 0, dp(4));
        chatMessages.addView(typingIndicator, lp);
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void hideTyping() {
        if (typingIndicator != null && chatMessages != null) {
            chatMessages.removeView(typingIndicator);
        }
        typingIndicator = null;
    }

    private void sendChatMessage(String question) {
        JSONArray history = new JSONArray(chatHistory);
        addHistory("user", question);
        if (chatMessages != null) showTyping();

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("history", history);
                payload.put("question", question);

                connection = (HttpURLConnection) new URL(SOLVER_URL + "/chat").openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(90000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Authorization", "Bearer " + authToken);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload.toString().getBytes("UTF-8"));
                }

                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
                String responseText;
                try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while (input != null && (count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    responseText = output.toString("UTF-8");
                }
                JSONObject response = new JSONObject(responseText);
                if (status < 200 || status >= 300) {
                    throw new Exception(response.optString("error", "Не удалось получить ответ."));
                }
                String answer = response.optString("text", "").trim();
                if (answer.isEmpty()) throw new Exception("ИИ вернул пустой ответ.");

                mainHandler.post(() -> {
                    addHistory("assistant", answer);
                    hideTyping();
                    appendChatMessage("assistant", answer);
                });
            } catch (Exception e) {
                String error = e.getMessage() == null ? "Не удалось отправить сообщение." : e.getMessage();
                mainHandler.post(() -> {
                    hideTyping();
                    appendChatMessage("assistant", "Не удалось ответить: " + error);
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private void solvePhoto(Uri photoUri) {
        final Dialog progress = showPopaProgress("ИИ читает пример и готовит решение...");

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                String mime = getContentResolver().getType(photoUri);
                if (mime == null || !(mime.equals("image/jpeg") || mime.equals("image/png") || mime.equals("image/webp"))) {
                    throw new Exception("Поддерживаются фотографии JPG, PNG и WebP. Выбери другое изображение.");
                }

                byte[] imageBytes;
                try (InputStream input = getContentResolver().openInputStream(photoUri);
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    if (input == null) throw new Exception("Не удалось открыть фото.");
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                        if (output.size() > 4_500_000) {
                            throw new Exception("Фото слишком большое. Выбери изображение поменьше.");
                        }
                    }
                    imageBytes = output.toByteArray();
                }

                JSONObject payload = new JSONObject();
                payload.put("mimeType", mime);
                payload.put("imageBase64", Base64.encodeToString(imageBytes, Base64.NO_WRAP));
                payload.put("question", "Реши математический пример или задачу на фото. Перепиши условие и объясни решение подробно по шагам.");

                connection = (HttpURLConnection) new URL(SOLVER_URL).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(90000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Authorization", "Bearer " + authToken);

                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload.toString().getBytes("UTF-8"));
                }

                int status = connection.getResponseCode();
                InputStream responseStream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
                String responseText;
                try (InputStream input = responseStream;
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while (input != null && (count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    responseText = output.toString("UTF-8");
                }

                JSONObject response = new JSONObject(responseText);
                if (status < 200 || status >= 300) {
                    throw new Exception(response.optString("error", "Сервер вернул ошибку. Попробуй позже."));
                }
                String answer = response.optString("text", "").trim();
                if (answer.isEmpty()) throw new Exception("ИИ не вернул решение. Попробуй сделать фото чётче.");

                mainHandler.post(() -> {
                    progress.dismiss();
                    chatHistory.clear();
                    addHistory("user", "Реши математический пример или задачу по отправленному фото.");
                    addHistory("assistant", answer);
                    openChat(answer);
                });
            } catch (Exception e) {
                String message = e.getMessage() == null ? "Не удалось обработать фото." : e.getMessage();
                mainHandler.post(() -> {
                    progress.dismiss();
                    showStyledMessage("Не получилось решить", message);
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }
    // Лёгкий статичный атмосферный фон: без фонового таймера и постоянных перерисовок.
    private static class MeshyAtmosphereDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private int cachedWidth = -1, cachedHeight = -1;
        private RadialGradient blueGlow, purpleGlow;
        private final long animationStart = SystemClock.uptimeMillis();
        private boolean frameScheduled = false;
        private final Runnable animationFrame = new Runnable() {
            @Override public void run() {
                frameScheduled = false;
                invalidateSelf();
            }
        };

        MeshyAtmosphereDrawable(float density) { this.density = density; }

        @Override public boolean setVisible(boolean visible, boolean restart) {
            if (!visible) {
                unscheduleSelf(animationFrame);
                frameScheduled = false;
            }
            boolean changed = super.setVisible(visible, restart);
            if (visible) invalidateSelf();
            return changed;
        }

        private void prepareGradients(int width, int height) {
            if (width == cachedWidth && height == cachedHeight) return;
            cachedWidth = width;
            cachedHeight = height;
            float max = Math.max(width, height);
            blueGlow = new RadialGradient(width * 0.78f, height * 0.18f, max * 0.76f,
                new int[]{0x663b69ff, 0x263044a0, 0x00080b12},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
            purpleGlow = new RadialGradient(width * 0.12f, height * 0.76f, max * 0.66f,
                new int[]{0x503f35c9, 0x20312b70, 0x00080b12},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            prepareGradients(w, h);
            canvas.drawColor(0xff080b12);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(blueGlow);
            canvas.drawRect(b, paint);
            paint.setShader(purpleGlow);
            canvas.drawRect(b, paint);
            paint.setShader(null);

            float step = density * 48f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density * 0.4f));
            paint.setColor(0x129ebcff);
            for (float x = b.left; x <= b.right; x += step) canvas.drawLine(x, b.top, x, b.bottom, paint);
            for (float y = b.top; y <= b.bottom; y += step) canvas.drawLine(b.left, y, b.right, y, paint);

            paint.setStyle(Paint.Style.FILL);
            float phase = (SystemClock.uptimeMillis() - animationStart) / 1000f;
            for (int i = 0; i < 22; i++) {
                float baseX = ((i * 47) % 97) / 97f * w;
                float baseY = ((i * 67) % 89) / 89f * h;
                float x = baseX + (float)Math.sin(phase * 0.32f + i) * density * (3f + i % 4);
                float y = baseY + (float)Math.cos(phase * 0.27f + i * 0.7f) * density * (4f + i % 3);
                paint.setColor(i % 3 == 0 ? 0x6683baff : 0x5570aaff);
                canvas.drawCircle(x, y, density * (0.8f + (i % 3) * 0.45f), paint);
            }
            paint.setColor(0x245e9cff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density);
            canvas.save();
            canvas.rotate(-18f + (float)Math.sin(phase * 0.16f) * 5f, w * 0.72f, h * 0.34f);
            canvas.drawOval(w * 0.47f, h * 0.13f, w * 0.99f, h * 0.53f, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
            if (isVisible() && !frameScheduled) {
                frameScheduled = true;
                scheduleSelf(animationFrame, SystemClock.uptimeMillis() + 180L);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}