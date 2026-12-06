package com.example.popacalculator;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.ClipData;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.File;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import android.widget.*;
import java.util.Locale;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private TextView display, expression;
    private String current = "0", operator = "", stored = "";
    private boolean fresh = true, scientific = false;
    private LinearLayout keys;
    private Uri selectedPhoto;
    private Uri cameraPhotoUri;
    private final ArrayList<JSONObject> chatHistory = new ArrayList<>();
    private LinearLayout chatMessages;
    private ScrollView chatScroll;
    private EditText chatInput;
    private AlertDialog chatDialog;
    private TextView typingIndicator;
    private static final String SOLVER_URL = "https://popa-math-solver.bust1516.workers.dev";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final int LIGHT = 0xffeee6d5;
    private static final int DARK = 0xff34483d;
    private static final int GOLD = 0xffc7a45b;
    private static final int INK = 0xff18231e;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        build();
    }

    private int dp(float x) {
        return (int)(x * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable tile(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), 0x557c725f);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(10));
        root.setBackgroundColor(INK);
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("♟  ПОПА", 21, LIGHT, true);
        title.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));

        Button mode = new Button(this);
        mode.setText("ƒx");
        mode.setTextColor(LIGHT);
        mode.setBackgroundTintList(android.content.res.ColorStateList.valueOf(DARK));
        mode.setOnClickListener(v -> {
            scientific = !scientific;
            mode.setText(scientific ? "123" : "ƒx");
            buildKeys();
        });
        header.addView(mode);
        root.addView(header);

        TextView photo = text("▧  РЕШИТЬ ПРИМЕР ПО ФОТО", 14, INK, true);
        photo.setBackground(tile(GOLD, 8));
        photo.setOnClickListener(v -> choosePhoto());
        LinearLayout.LayoutParams photoLp = new LinearLayout.LayoutParams(-1, dp(46));
        photoLp.setMargins(0, dp(8), 0, dp(8));
        root.addView(photo, photoLp);

        TextView chat = text("♙  ТЕКСТОВЫЙ ЧАТ С ИИ", 14, LIGHT, true);
        chat.setBackground(tile(DARK, 8));
        chat.setOnClickListener(v -> openChat(null));
        LinearLayout.LayoutParams chatLp = new LinearLayout.LayoutParams(-1, dp(44));
        chatLp.setMargins(0, 0, 0, dp(8));
        root.addView(chat, chatLp);

        expression = text("", 17, 0xffc7bda9, false);
        expression.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        root.addView(expression, new LinearLayout.LayoutParams(-1, dp(34)));

        display = text(current, 48, LIGHT, true);
        display.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        display.setSingleLine(true);
        root.addView(display, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView motto = text("♜   CHESS CALCULATOR   ♞", 11, 0xffb7aa91, true);
        root.addView(motto, new LinearLayout.LayoutParams(-1, dp(25)));

        keys = new LinearLayout(this);
        keys.setOrientation(LinearLayout.VERTICAL);
        root.addView(keys);
        buildKeys();
    }

    private void buildKeys() {
        keys.removeAllViews();
        if (scientific) {
            addRow(new String[]{"sin","cos","tan","√"});
            addRow(new String[]{"ln","log","x²","π"});
            addRow(new String[]{"(",")","^","÷"});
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
            boolean function = s.matches("AC|\\+/-|%|sin|cos|tan|√|ln|log|x²|π|\\(|\\)");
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
                    current = fmt(r); operator = ""; stored = ""; fresh = true;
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
        new AlertDialog.Builder(this)
            .setTitle("Добавить пример")
            .setItems(new String[]{"📷  Сфотографировать", "▧  Выбрать из галереи"}, (dialog, which) -> {
                if (which == 0) takePhoto();
                else chooseFromGallery();
            })
            .show();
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
            new AlertDialog.Builder(this)
                .setTitle("Не удалось открыть камеру")
                .setMessage(e.getMessage() == null ? "Попробуй выбрать фото из галереи." : e.getMessage())
                .setPositiveButton("ОК", null)
                .show();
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
            new AlertDialog.Builder(this)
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
        } catch (Exception ignored) { }
    }

    private void openChat(String initialAnswer) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        panel.setBackgroundColor(INK);

        TextView heading = text("♟  ПОМОЩНИК ПО МАТЕМАТИКЕ", 17, GOLD, true);
        panel.addView(heading, new LinearLayout.LayoutParams(-1, dp(48)));

        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.addView(chatMessages);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollLp.setMargins(0, dp(6), 0, dp(10));
        panel.addView(chatScroll, scrollLp);

        LinearLayout composer = new LinearLayout(this);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        chatInput = new EditText(this);
        chatInput.setTextColor(LIGHT);
        chatInput.setHintTextColor(0xffb7aa91);
        chatInput.setHint("Спроси или попроси дополнить...");
        chatInput.setTextSize(15);
        chatInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        chatInput.setBackground(tile(DARK, 8));
        composer.addView(chatInput, new LinearLayout.LayoutParams(0, dp(52), 1));

        Button send = new Button(this);
        send.setText("➤");
        send.setTextSize(19);
        send.setTextColor(INK);
        send.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GOLD));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(58), dp(52));
        sendLp.setMargins(dp(8), 0, 0, 0);
        composer.addView(send, sendLp);
        panel.addView(composer);

        chatDialog = new AlertDialog.Builder(this).setView(panel)
            .setNegativeButton("Закрыть", null).create();
        send.setOnClickListener(v -> {
            String question = chatInput.getText().toString().trim();
            if (!question.isEmpty()) {
                chatInput.setText("");
                appendChatMessage("user", question);
                sendChatMessage(question);
            }
        });

        if (chatHistory.isEmpty()) {
            appendChatMessage("assistant", initialAnswer == null
                ? "Привет! Напиши математический вопрос или попроси объяснить тему. Если ты только что решил пример по фото, продолжай задавать вопросы здесь."
                : initialAnswer);
        } else {
            for (JSONObject item : chatHistory) {
                appendChatMessage(item.optString("role"), item.optString("content"));
            }
        }
        chatDialog.show();
        chatDialog.getWindow().setLayout(-1, (int)(getResources().getDisplayMetrics().heightPixels * 0.82));
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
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

        TextView sender = text(user ? "ТЫ" : "♟  ПОПА ИИ", 10,
            user ? 0xffc7a45b : 0xffc7bda9, true);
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
        typingIndicator = text("♟  ПОПА ИИ ПЕЧАТАЕТ...", 11, GOLD, true);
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
        if (chatDialog != null && chatDialog.isShowing()) showTyping();

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                JSONObject payload = new JSONObject();
                payload.put("history", history);
                payload.put("question", question);

                connection = (HttpURLConnection) new URL(SOLVER_URL).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(90000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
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
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("ИИ читает пример и готовит решение...");
        progress.setCancelable(false);
        progress.show();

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
                    new AlertDialog.Builder(this)
                        .setTitle("Не получилось решить")
                        .setMessage(message)
                        .setPositiveButton("ОК", null)
                        .show();
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }
}
