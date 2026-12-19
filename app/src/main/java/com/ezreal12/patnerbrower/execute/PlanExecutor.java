package com.ezreal12.patnerbrower.execute;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.WebView;

import com.ezreal12.patnerbrower.api.LlmApiService;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PlanExecutor {
    private static final String TAG = "PlanExecutor";
    
    private final LlmApiService apiService;
    private final WebView webView;
    private final Context context;
    private final Handler mainHandler;
    
    private List<String> plans;
    private int currentPlanIndex = 0;
    private boolean isExecuting = false;
    private int retryCount = 0;
    private static final int MAX_RETRIES = 2;
    
    public interface PlanExecutorCallback {
        void onPlanStepStart(String plan, int currentStep, int totalSteps);
        void onPlanStepComplete(String plan, int currentStep, int totalSteps);
        void onAllPlansComplete();
        void onPlanExecutionFailed(String errorMessage);
    }
    
    private PlanExecutorCallback callback;
    
    public PlanExecutor(Context context, WebView webView) {
        this.context = context;
        this.webView = webView;
        this.apiService = new LlmApiService(context);
        this.plans = new ArrayList<>();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }
    
    public void setCallback(PlanExecutorCallback callback) {
        this.callback = callback;
    }
    
    public void generatePlans(String userInstruction) {
        // 실행 중인 작업이 있으면 중단
        if (isExecuting) {
            if (callback != null) {
                callback.onPlanExecutionFailed("이미 실행 중인 계획이 있습니다.");
            }
            return;
        }
        
        // API를 통해 계획 생성
        apiService.generatePlan(userInstruction, new LlmApiService.LlmPlanCallback() {
            @Override
            public void onPlansReceived(List<String> receivedPlans) {
                plans = receivedPlans;
                currentPlanIndex = 0;
                
                if (plans.isEmpty()) {
                    if (callback != null) {
                        callback.onPlanExecutionFailed("생성된 계획이 없습니다.");
                    }
                    return;
                }
                
                // 계획 실행 시작
                executePlans();
            }
            
            @Override
            public void onFailure(String errorMessage) {
                Log.e(TAG, "계획 생성 실패: " + errorMessage);
                if (callback != null) {
                    callback.onPlanExecutionFailed("계획 생성 실패: " + errorMessage);
                }
            }
        });
    }
    
    private void executePlans() {
        isExecuting = true;
        // 메인 스레드에서 실행
        mainHandler.post(this::executeNextPlan);
    }
    
    private void executeNextPlan() {
        if (currentPlanIndex >= plans.size()) {
            // 모든 계획 실행 완료
            isExecuting = false;
            if (callback != null) {
                callback.onAllPlansComplete();
            }
            return;
        }
        
        String currentPlan = plans.get(currentPlanIndex);
        
        if (callback != null) {
            callback.onPlanStepStart(currentPlan, currentPlanIndex + 1, plans.size());
        }
        
        // 현재 HTML 내용 가져오기 (메인 스레드에서 실행)
        webView.evaluateJavascript(
                "(function() { return document.documentElement.outerHTML; })();",
                html -> {
                    // HTML 문자열 처리
                    String formattedHtml = formatHtml(html);
                    
                    // 전처리 - 불필요한 태그 제거
                    String cleanedHtml = cleanHtml(formattedHtml);
                    
                    // LLM에 HTML과 계획을 전달하여 JavaScript 코드 생성
                    apiService.generateCodeForPlan(currentPlan, cleanedHtml, new LlmApiService.LlmCodeCallback() {
                        @Override
                        public void onCodeReceived(String code) {
                            // 생성된 JavaScript 코드 실행 (메인 스레드에서 실행)
                            mainHandler.post(() -> executeJavaScriptCode(code));
                        }
                        
                        @Override
                        public void onFailure(String errorMessage) {
                            Log.e(TAG, "코드 생성 실패: " + errorMessage);
                            isExecuting = false;
                            if (callback != null) {
                                mainHandler.post(() -> callback.onPlanExecutionFailed("코드 생성 실패: " + errorMessage));
                            }
                        }
                    });
                });
    }
    
    private void executeJavaScriptCode(String code) {
        // WebView에서 JavaScript 코드 실행 (이미 메인 스레드에서 실행 중)
        webView.evaluateJavascript(code, result -> {
            Log.d(TAG, "JavaScript 실행 결과: " + result);
            
            // 작업 수행 후 약간의 지연 시간 추가 (페이지 로딩 및 DOM 업데이트를 위한 시간)
            mainHandler.postDelayed(this::verifyPlanExecution, 1000);
        });
    }
    
    private void verifyPlanExecution() {
        // 현재 HTML 내용 가져와서 작업이 잘 수행되었는지 확인
        // 실행 이후 최신 HTML 내용을 가져오기 위해 evaluateJavascript 사용
        webView.evaluateJavascript(
                "(function() { return document.documentElement.outerHTML; })();",
                html -> {
                    String formattedHtml = formatHtml(html);
                    String cleanedHtml = cleanHtml(formattedHtml);
                    String currentPlan = plans.get(currentPlanIndex);
                    
                    // LLM에 최신 HTML과 계획을 전달하여 실행 성공 여부 확인
                    apiService.verifyPlanExecution(currentPlan, cleanedHtml, new LlmApiService.LlmVerificationCallback() {
                        @Override
                        public void onVerificationResult(boolean isSuccessful, String feedback) {
                            if (isSuccessful) {
                                // 성공 - 다음 단계로 진행
                                if (callback != null) {
                                    mainHandler.post(() -> callback.onPlanStepComplete(currentPlan, currentPlanIndex + 1, plans.size()));
                                }
                                // 다음 계획으로 이동
                                currentPlanIndex++;
                                retryCount = 0; // 재시도 카운트 초기화
                                
                                // 다음 계획 실행 전 약간의 지연 추가 (페이지 로딩 대기 등을 위해)
                                mainHandler.postDelayed(PlanExecutor.this::executeNextPlan, 1000);
                            } else {
                                // 실패 - 재시도 또는 실패 처리
                                if (retryCount < MAX_RETRIES) {
                                    retryCount++;
                                    Log.d(TAG, "작업 실행 실패, 재시도 " + retryCount + ": " + feedback);
                                    
                                    // LLM에 수정된 계획으로 다시 시도
                                    apiService.generateCodeForPlan(currentPlan + " (피드백: " + feedback + ")", 
                                            cleanedHtml, new LlmApiService.LlmCodeCallback() {
                                        @Override
                                        public void onCodeReceived(String updatedCode) {
                                            mainHandler.post(() -> executeJavaScriptCode(updatedCode));
                                        }
                                        
                                        @Override
                                        public void onFailure(String errorMessage) {
                                            mainHandler.post(() -> {
                                                Log.e(TAG, "수정된 코드 생성 실패: " + errorMessage);
                                                // 재시도 실패 시 다음 단계로 진행
                                                proceedToNextPlan();
                                            });
                                        }
                                    });
                                } else {
                                    // 최대 재시도 횟수를 초과하면 다음 단계로 진행
                                    Log.d(TAG, "최대 재시도 횟수 초과, 다음 단계로 진행: " + feedback);
                                    proceedToNextPlan();
                                }
                            }
                        }
                        
                        @Override
                        public void onFailure(String errorMessage) {
                            Log.e(TAG, "검증 실패: " + errorMessage);
                            // 검증 실패 시 다음 단계로 진행
                            proceedToNextPlan();
                        }
                    });
                });
    }
    
    private void proceedToNextPlan() {
        // 현재 단계 완료 (성공하지 못했더라도)
        String currentPlan = plans.get(currentPlanIndex);
        if (callback != null) {
            mainHandler.post(() -> callback.onPlanStepComplete(currentPlan, currentPlanIndex + 1, plans.size()));
        }
        
        // 다음 계획으로 이동
        currentPlanIndex++;
        retryCount = 0; // 재시도 카운트 초기화
        
        // 다음 계획 실행
        mainHandler.postDelayed(this::executeNextPlan, 1000);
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
    
    // HTML 정리 - 불필요한 태그 제거
    private String cleanHtml(String html) {
        // 불필요한 meta, script, style 태그 제거
        String cleaned = html;
        
        // <head> 내부 내용 축소
        Pattern headPattern = Pattern.compile("<head>.*?</head>", Pattern.DOTALL);
        Matcher headMatcher = headPattern.matcher(cleaned);
        if (headMatcher.find()) {
            cleaned = headMatcher.replaceAll("<head>[head 내용 생략]</head>");
        }
        
        // <script> 태그 제거
        Pattern scriptPattern = Pattern.compile("<script\\b[^<]*(?:(?!</script>)<[^<]*)*</script>", Pattern.DOTALL);
        Matcher scriptMatcher = scriptPattern.matcher(cleaned);
        cleaned = scriptMatcher.replaceAll("");
        
        // <style> 태그 제거
        Pattern stylePattern = Pattern.compile("<style\\b[^<]*(?:(?!</style>)<[^<]*)*</style>", Pattern.DOTALL);
        Matcher styleMatcher = stylePattern.matcher(cleaned);
        cleaned = styleMatcher.replaceAll("");
        
        // SVG, 긴 클래스명, 불필요한 데이터 속성 등 압축
        Pattern svgPattern = Pattern.compile("<svg\\b[^<]*(?:(?!</svg>)<[^<]*)*</svg>", Pattern.DOTALL);
        Matcher svgMatcher = svgPattern.matcher(cleaned);
        cleaned = svgMatcher.replaceAll("<svg>[svg 내용 생략]</svg>");
        
        // 긴 클래스명 축약
        cleaned = cleaned.replaceAll("class=\"[^\"]{50,}\"", "class=\"[긴 클래스명 생략]\"");
        
        // 데이터 속성 축약
        cleaned = cleaned.replaceAll("data-[a-zA-Z0-9\\-]+=\"[^\"]*\"", "data-*=\"[데이터 속성 생략]\"");
        
        // HTML 크기가 너무 큰 경우 주요 콘텐츠만 유지
        if (cleaned.length() > 8000) {
            // <body> 태그 내용만 추출
            Pattern bodyPattern = Pattern.compile("<body[^>]*>(.*?)</body>", Pattern.DOTALL);
            Matcher bodyMatcher = bodyPattern.matcher(cleaned);
            if (bodyMatcher.find()) {
                String bodyContent = bodyMatcher.group(1);
                if (bodyContent.length() > 7000) {
                    // 너무 긴 경우 주요 콘텐츠 영역만 유지 (예: <main>, <div id="content"> 등)
                    Pattern mainContentPattern = Pattern.compile("<(main|div\\s+id=\"(content|main|app)\"|article)[^>]*>(.*?)</\\1>", Pattern.DOTALL);
                    Matcher mainContentMatcher = mainContentPattern.matcher(bodyContent);
                    if (mainContentMatcher.find()) {
                        String mainContent = mainContentMatcher.group(3);
                        cleaned = "<html><body>" + mainContent + "</body></html>";
                    } else {
                        // 주요 콘텐츠를 찾지 못한 경우 body 내용을 잘라냄
                        cleaned = "<html><body>" + bodyContent.substring(0, 7000) + "... [내용 생략]</body></html>";
                    }
                } else {
                    cleaned = "<html><body>" + bodyContent + "</body></html>";
                }
            }
        }
        
        return cleaned;
    }
    
    // 계획 실행 취소
    public void cancelExecution() {
        isExecuting = false;
    }
    
    // 계획 목록 반환
    public List<String> getPlans() {
        return plans;
    }
    
    // 현재 계획 인덱스 반환
    public int getCurrentPlanIndex() {
        return currentPlanIndex;
    }
    
    // 실행 중인지 확인
    public boolean isExecuting() {
        return isExecuting;
    }
} 