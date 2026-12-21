package com.example.webebookdownloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private WebView web;
    private EditText address;
    private TextView status;
    private String pendingText = "";

    private static class PageLink {
        final String title, url;
        PageLink(String title, String url) { this.title = title; this.url = url; }
        @Override public String toString() { return title + "\n" + url; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12, 12, 12, 8);
        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("粘贴小说目录网址");
        root.addView(address, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(this);
        Button open = new Button(this); open.setText("打开网页");
        Button scan = new Button(this); scan.setText("识别链接");
        Button export = new Button(this); export.setText("导出当前章节 TXT");
        actions.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(scan, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(actions);
        root.addView(export);
        status = new TextView(this); status.setText("先粘贴目录网址并打开。");
        root.addView(status);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        open.setOnClickListener(v -> {
            String url = address.getText().toString().trim();
            if (!url.startsWith("https://") && !url.startsWith("http://")) url = "https://" + url;
            if (url.length() > 8) { address.setText(url); web.loadUrl(url); status.setText("正在加载网页…"); }
            else toast("请先输入网址");
        });
        scan.setOnClickListener(v -> scanLinks());
        export.setOnClickListener(v -> extractCurrentPage());
    }

    private void scanLinks() {
        web.evaluateJavascript("(function(){return JSON.stringify(Array.from(document.querySelectorAll('a[href]')).map(a=>({t:(a.innerText||a.title||'').trim(),u:a.href})).filter(x=>x.t&&/^https?:/.test(x.u)).slice(0,300));})()", value -> {
            try {
                String json = value == null ? "[]" : value;
                Object decoded = new org.json.JSONTokener(json).nextValue();
                String arrayJson = decoded instanceof String ? (String) decoded : json;
                org.json.JSONArray arr = new org.json.JSONArray(arrayJson);
                List<PageLink> links = new ArrayList<>();
                for (int i=0;i<arr.length();i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    String t = o.optString("t"), u = o.optString("u");
                    if (!t.isEmpty() && !u.isEmpty()) links.add(new PageLink(t, u));
                }
                if (links.isEmpty()) { toast("没有识别到可用链接"); return; }
                String[] labels = new String[links.size()];
                for (int i=0;i<links.size();i++) labels[i] = links.get(i).title;
                new AlertDialog.Builder(this).setTitle("选择要打开的章节/链接")
                    .setItems(labels, (d, which) -> { PageLink p=links.get(which); address.setText(p.url); web.loadUrl(p.url); status.setText("已打开：" + p.title); })
                    .setNegativeButton("取消", null).show();
            } catch (Exception e) { toast("链接解析失败，请重试"); }
        });
    }

    private void extractCurrentPage() {
        web.evaluateJavascript("(function(){var e=document.querySelector('article, main, #content, .content, .chapter-content, .read-content');return (e||document.body).innerText||'';})()", value -> {
            String text = value == null ? "" : value;
            try {
                Object decoded = new org.json.JSONTokener(text).nextValue();
                pendingText = decoded instanceof String ? ((String) decoded).trim() : text.trim();
            } catch (Exception e) { pendingText = text.trim(); }
            if (pendingText.length() < 80) { toast("提取内容较少，可能需要适配该网站"); return; }
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE, "章节.txt");
            startActivityForResult(intent, 7);
        });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 7 && resultCode == RESULT_OK && data != null) {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out != null) out.write(pendingText.getBytes(StandardCharsets.UTF_8));
                toast("TXT 已保存");
            } catch (Exception e) { toast("保存失败：" + e.getMessage()); }
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
