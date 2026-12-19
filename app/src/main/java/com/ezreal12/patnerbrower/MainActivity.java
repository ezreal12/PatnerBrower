package com.ezreal12.patnerbrower;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.os.Bundle;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ezreal12.patnerbrower.config.SecureConfig;
import com.ezreal12.patnerbrower.execute.PlanExecutor;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    private WebView webView;
    private Button btnViewHtml;
    private Button btnInstruction;
    
    private SecureConfig secureConfig;
    private PlanExecutor planExecutor;
    private Dialog executionDialog;
    
    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        
        Log.d(TAG, "onCreate: 액티비티 생성 시작");
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // 뒤로가기 처리 설정
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    Log.d(TAG, "onBackPressed: 웹뷰 뒤로가기");
                    webView.goBack();
                } else {
                    Log.d(TAG, "onBackPressed: 앱 종료");
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        
        // 설정 초기화
        secureConfig = new SecureConfig(this);
        
        // 뷰 초기화
        initViews();
        // 웹뷰 설정
        setupWebView();
        // 버튼 이벤트 설정
        setupButtons();
        
        // PlanExecutor 초기화
        planExecutor = new PlanExecutor(this, webView);
        planExecutor.setCallback(new PlanExecutor.PlanExecutorCallback() {
            @Override
            public void onPlanStepStart(String plan, int currentStep, int totalSteps) {
                runOnUiThread(() -> updateExecutionUI(plan, currentStep, totalSteps, false));
            }

            @Override
            public void onPlanStepComplete(String plan, int currentStep, int totalSteps) {
                runOnUiThread(() -> updateExecutionUI(plan, currentStep, totalSteps, true));
            }

            @Override
            public void onAllPlansComplete() {
                runOnUiThread(() -> {
                    if (executionDialog != null && executionDialog.isShowing()) {
                        executionDialog.dismiss();
                    }
                    Toast.makeText(MainActivity.this, "모든 작업이 완료되었습니다", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onPlanExecutionFailed(String errorMessage) {
                runOnUiThread(() -> {
                    if (executionDialog != null && executionDialog.isShowing()) {
                        executionDialog.dismiss();
                    }
                    Toast.makeText(MainActivity.this, "작업 실패: " + errorMessage, Toast.LENGTH_LONG).show();
                });
            }
        });
        
        Log.d(TAG, "onCreate: 액티비티 생성 완료");
    }

    private void initViews() {
        Log.d(TAG, "initViews: 뷰 초기화 시작");
        webView = findViewById(R.id.webView);
        btnViewHtml = findViewById(R.id.btnViewHtml);
        btnInstruction = findViewById(R.id.btnInstruction);
        Log.d(TAG, "initViews: 뷰 초기화 완료");
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        Log.d(TAG, "setupWebView: 웹뷰 설정 시작");
        
        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        
        // 자바스크립트 인터페이스 추가
        webView.addJavascriptInterface(new WebAppInterface(), "Android");
        
        // 웹뷰 클라이언트 설정
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                Log.d(TAG, "onPageFinished: 페이지 로딩 완료 - " + url);
            }
        });
        
        // 초기 URL 로드
        webView.loadUrl("https://www.google.com");
        Log.d(TAG, "setupWebView: 초기 URL(https://www.google.com) 로드");
        
        Log.d(TAG, "setupWebView: 웹뷰 설정 완료");
    }

    private void setupButtons() {
        Log.d(TAG, "setupButtons: 버튼 이벤트 설정 시작");
        
        btnViewHtml.setOnClickListener(v -> {
            Log.d(TAG, "HTML 보기 버튼 클릭");
            getHtmlContent();
        });
        
        btnInstruction.setOnClickListener(v -> {
            Log.d(TAG, "지시 입력 버튼 클릭");
            showInstructionDialog();
        });
        
        Log.d(TAG, "setupButtons: 버튼 이벤트 설정 완료");
    }

    // HTML 콘텐츠 가져오기
    private void getHtmlContent() {
        Log.d(TAG, "getHtmlContent: HTML 콘텐츠 요청 시작");
        webView.evaluateJavascript(
                "(function() { return document.documentElement.outerHTML; })();",
                html -> {
                    Log.d(TAG, "getHtmlContent: HTML 콘텐츠 가져오기 성공");
                    // HTML 문자열 처리 (따옴표 제거 및 이스케이프 문자 처리)
                    String formattedHtml = formatHtml(html);
                    showHtmlDialog(formattedHtml);
                });
    }
    
    // HTML 포맷팅 (따옴표 및 이스케이프 문자 처리)
    private String formatHtml(String html) {
        if (html.startsWith("\"") && html.endsWith("\"")) {
            html = html.substring(1, html.length() - 1);
        }
        return html.replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\r", "")
                .replace("\\t", "  ")
                .replace("\\\\", "\\");
    }
    
    // HTML 내용을 보여주는 다이얼로그
    private void showHtmlDialog(String html) {
        Log.d(TAG, "showHtmlDialog: HTML 다이얼로그 표시");
        
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("HTML 내용");
        
        // 스크롤 가능한 텍스트뷰를 사용한 커스텀 레이아웃
        WebView dialogWebView = new WebView(this);
        dialogWebView.loadDataWithBaseURL(null, 
                "<html><head><meta name='viewport' content='width=device-width, initial-scale=1.0'></head>" +
                "<body><pre style='white-space: pre-wrap; word-wrap: break-word;'>" + 
                html.replace("<", "&lt;").replace(">", "&gt;") + 
                "</pre></body></html>", 
                "text/html", 
                "UTF-8", 
                null);
        
        builder.setView(dialogWebView);
        builder.setPositiveButton("닫기", (dialog, which) -> dialog.dismiss());
        
        AlertDialog dialog = builder.create();
        dialog.show();
    }
    
    // 지시 입력 다이얼로그 표시
    private void showInstructionDialog() {
        Log.d(TAG, "showInstructionDialog: 지시 입력 다이얼로그 표시");
        
        Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_instruction_input);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        
        EditText editTextInstruction = dialog.findViewById(R.id.editTextInstruction);
        Button btnSendInstruction = dialog.findViewById(R.id.btnSendInstruction);
        Button btnCancel = dialog.findViewById(R.id.btnCancel);
        
        btnSendInstruction.setOnClickListener(v -> {
            String instruction = editTextInstruction.getText().toString().trim();
            if (instruction.isEmpty()) {
                Toast.makeText(this, "지시를 입력해주세요", Toast.LENGTH_SHORT).show();
                return;
            }
            
            dialog.dismiss();
            
            // 실행 상태 다이얼로그 표시
            showExecutionDialog();
            
            // PlanExecutor를 통한 계획 생성 및 실행
            planExecutor.generatePlans(instruction);
        });
        
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        
        dialog.show();
    }
    
    // 실행 상태 다이얼로그 표시
    private void showExecutionDialog() {
        Log.d(TAG, "showExecutionDialog: 실행 상태 다이얼로그 표시");
        
        executionDialog = new Dialog(this);
        executionDialog.setContentView(R.layout.dialog_execution_status);
        executionDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        executionDialog.setCancelable(false);
        
        Button btnCancel = executionDialog.findViewById(R.id.btnCancel);
        btnCancel.setOnClickListener(v -> {
            planExecutor.cancelExecution();
            executionDialog.dismiss();
            Toast.makeText(this, "실행이 취소되었습니다", Toast.LENGTH_SHORT).show();
        });
        
        executionDialog.show();
    }
    
    // 실행 상태 UI 업데이트
    private void updateExecutionUI(String plan, int currentStep, int totalSteps, boolean isComplete) {
        if (executionDialog == null || !executionDialog.isShowing()) return;
        
        ProgressBar progressBar = executionDialog.findViewById(R.id.progressBar);
        TextView textViewProgress = executionDialog.findViewById(R.id.textViewProgress);
        TextView textViewCurrentStep = executionDialog.findViewById(R.id.textViewCurrentStep);
        LinearLayout linearLayoutSteps = executionDialog.findViewById(R.id.linearLayoutSteps);
        
        // 프로그레스바 업데이트
        progressBar.setMax(totalSteps);
        progressBar.setProgress(currentStep);
        
        // 텍스트 업데이트
        textViewProgress.setText(currentStep + "/" + totalSteps + " 단계");
        
        if (isComplete) {
            // 완료된 단계인 경우
            textViewCurrentStep.setText("완료된 단계: " + plan);
            
            // 완료된 단계를 목록에 추가
            TextView stepView = new TextView(this);
            stepView.setText(currentStep + ". " + plan + " ✓");
            stepView.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark));
            stepView.setPadding(0, 4, 0, 4);
            linearLayoutSteps.addView(stepView);
        } else {
            // 실행 중인 단계인 경우
            textViewCurrentStep.setText("실행 중: " + plan);
        }
    }
    
    // 웹뷰에서 사용할 자바스크립트 인터페이스
    private class WebAppInterface {
        @JavascriptInterface
        public void showToast(String message) {
            Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
        }
    }
}