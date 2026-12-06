package com.example.popacalculator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextView display, expression;
    private String current = "0", operator = "", stored = "";
    private boolean fresh = true, scientific = false;
    private LinearLayout keys;
    private Uri selectedPhoto;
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
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, "Выбери фото с примером"), 41);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 41 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            selectedPhoto = data.getData();
            new AlertDialog.Builder(this)
                .setTitle("Фото выбрано")
                .setMessage("Изображение выбрано. Чтобы распознать пример и объяснить решение, нужно подключить защищённый ИИ-сервер. Само распознавание пока не включено.")
                .setPositiveButton("Понятно", null)
                .show();
        }
    }
}
