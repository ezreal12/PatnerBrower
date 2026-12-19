package com.ezreal12.patnerbrower.api;

import android.content.Context;
import android.util.Log;

import com.ezreal12.patnerbrower.config.SecureConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class LlmApiService {
    private static final String TAG = "LlmApiService";
    private static final String API_BASE_URL = "https://api.arliai.com/v1/chat/completions";
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    
    // 최적화된 영문 시스템 프롬프트
    private static final String SYSTEM_PROMPT_PLAN = "As a web browser automation expert, create a step-by-step, sequential plan for the task. Number each step and keep them concise and actionable.";
    private static final String SYSTEM_PROMPT_CODE = "As a web automation expert, write only the JavaScript code needed to perform the given task based on the HTML provided. Code should be self-contained and runnable in a WebView context.";
    private static final String SYSTEM_PROMPT_VERIFY = "As a web browser task verification expert, determine if the task has been successfully completed based on the current page HTML. Respond with 'Success: reason' or 'Failure: reason' with a brief explanation.";
    
    private final OkHttpClient client;
    private final SecureConfig secureConfig;
    
    public interface LlmApiCallback {
        void onSuccess(String response);
        void onFailure(String errorMessage);
    }
    
    public interface LlmPlanCallback {
        void onPlansReceived(List<String> plans);
        void onFailure(String errorMessage);
    }
    
    public interface LlmCodeCallback {
        void onCodeReceived(String code);
        void onFailure(String errorMessage);
    }
    
    public interface LlmVerificationCallback {
        void onVerificationResult(boolean isSuccessful, String feedback);
        void onFailure(String errorMessage);
    }
    
    public LlmApiService(Context context) {
        secureConfig = new SecureConfig(context);
        client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }
    
    // 시스템 프롬프트와 사용자 지시를 LLM에 전달하여 웹 브라우저 작업 계획 생성
    public void generatePlan(String userInstruction, LlmPlanCallback callback) {
        if (!secureConfig.isApiKeySet()) {
            callback.onFailure("API 키가 설정되지 않았습니다.");
            return;
        }
        
        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("model", secureConfig.getModel());
            
            JSONArray messages = new JSONArray();
            
            // 시스템 프롬프트 추가
            JSONObject systemMessage = new JSONObject();
            systemMessage.put("role", "system");
            systemMessage.put("content", SYSTEM_PROMPT_PLAN);
            
            // 사용자 지시 추가
            JSONObject userMessage = new JSONObject();
            userMessage.put("role", "user");
            userMessage.put("content", "Create a step-by-step plan to complete the following task: " + userInstruction);
            
            messages.put(systemMessage);
            messages.put(userMessage);
            
            jsonBody.put("messages", messages);
            jsonBody.put("temperature", 0.5);
            jsonBody.put("max_tokens", 1024);
            
            RequestBody body = RequestBody.create(jsonBody.toString(), JSON);
            Request request = new Request.Builder()
                    .url(API_BASE_URL)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer " + secureConfig.getApiKey())
                    .post(body)
                    .build();
            
            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e(TAG, "API 호출 실패: " + e.getMessage());
                    callback.onFailure("API 호출 실패: " + e.getMessage());
                }
                
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String responseBody = response.body().string();
                    if (!response.isSuccessful()) {
                        Log.e(TAG, "API 오류 응답: " + responseBody);
                        callback.onFailure("API 오류: " + response.code());
                        return;
                    }
                    
                    try {
                        JSONObject jsonResponse = new JSONObject(responseBody);
                        JSONArray choices = jsonResponse.getJSONArray("choices");
                        if (choices.length() > 0) {
                            JSONObject choice = choices.getJSONObject(0);
                            JSONObject message = choice.getJSONObject("message");
                            String content = message.getString("content");
                            
                            // 계획을 개별 단계로 파싱
                            List<String> plans = parsePlans(content);
                            callback.onPlansReceived(plans);
                        } else {
                            callback.onFailure("응답에서 선택 항목을 찾을 수 없습니다");
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON 파싱 오류: " + e.getMessage());
                        callback.onFailure("응답 파싱 오류: " + e.getMessage());
                    }
                }
            });
            
        } catch (JSONException e) {
            Log.e(TAG, "JSON 생성 오류: " + e.getMessage());
            callback.onFailure("요청 생성 오류: " + e.getMessage());
        }
    }
    
    // HTML과 계획을 LLM에 전달하여 실행 코드 생성
    public void generateCodeForPlan(String plan, String htmlContent, LlmCodeCallback callback) {
        if (!secureConfig.isApiKeySet()) {
            callback.onFailure("API 키가 설정되지 않았습니다.");
            return;
        }
        
        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("model", secureConfig.getModel());
            
            JSONArray messages = new JSONArray();
            
            // 시스템 프롬프트 추가
            JSONObject systemMessage = new JSONObject();
            systemMessage.put("role", "system");
            systemMessage.put("content", SYSTEM_PROMPT_CODE);
            
            // 작업과 HTML 내용 추가
            JSONObject userMessage = new JSONObject();
            userMessage.put("role", "user");
            String truncatedHtml = htmlContent;
            if (htmlContent.length() > 10000) {
                truncatedHtml = htmlContent.substring(0, 10000) + "...";
            }
            userMessage.put("content", "Write JavaScript code to perform the following task: " + plan + "\n\nCurrent page HTML:\n" + truncatedHtml);
            
            messages.put(systemMessage);
            messages.put(userMessage);
            
            jsonBody.put("messages", messages);
            jsonBody.put("temperature", 0.3);
            jsonBody.put("max_tokens", 2048);
            
            RequestBody body = RequestBody.create(jsonBody.toString(), JSON);
            Request request = new Request.Builder()
                    .url(API_BASE_URL)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer " + secureConfig.getApiKey())
                    .post(body)
                    .build();
            
            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e(TAG, "API 호출 실패: " + e.getMessage());
                    callback.onFailure("API 호출 실패: " + e.getMessage());
                }
                
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String responseBody = response.body().string();
                    if (!response.isSuccessful()) {
                        Log.e(TAG, "API 오류 응답: " + responseBody);
                        callback.onFailure("API 오류: " + response.code());
                        return;
                    }
                    
                    try {
                        JSONObject jsonResponse = new JSONObject(responseBody);
                        JSONArray choices = jsonResponse.getJSONArray("choices");
                        if (choices.length() > 0) {
                            JSONObject choice = choices.getJSONObject(0);
                            JSONObject message = choice.getJSONObject("message");
                            String content = message.getString("content");
                            
                            // 코드 부분 추출
                            String code = extractCodeFromResponse(content);
                            callback.onCodeReceived(code);
                        } else {
                            callback.onFailure("응답에서 선택 항목을 찾을 수 없습니다");
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON 파싱 오류: " + e.getMessage());
                        callback.onFailure("응답 파싱 오류: " + e.getMessage());
                    }
                }
            });
            
        } catch (JSONException e) {
            Log.e(TAG, "JSON 생성 오류: " + e.getMessage());
            callback.onFailure("요청 생성 오류: " + e.getMessage());
        }
    }
    
    // 작업 수행 성공 여부 검증
    public void verifyPlanExecution(String plan, String htmlContent, LlmVerificationCallback callback) {
        if (!secureConfig.isApiKeySet()) {
            callback.onFailure("API 키가 설정되지 않았습니다.");
            return;
        }
        
        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("model", secureConfig.getModel());
            
            JSONArray messages = new JSONArray();
            
            // 시스템 프롬프트 추가
            JSONObject systemMessage = new JSONObject();
            systemMessage.put("role", "system");
            systemMessage.put("content", SYSTEM_PROMPT_VERIFY);
            
            // 작업과 HTML 내용 추가
            JSONObject userMessage = new JSONObject();
            userMessage.put("role", "user");
            String truncatedHtml = htmlContent;
            if (htmlContent.length() > 10000) {
                truncatedHtml = htmlContent.substring(0, 10000) + "...";
            }
            userMessage.put("content", "Evaluate if the following task has been successfully completed: " + plan + 
                    "\nCurrent page HTML:\n" + truncatedHtml + 
                    "\n\nIf the task was completed successfully, respond with 'Success: reason'. If not, respond with 'Failure: reason'. Keep the explanation brief.");
            
            messages.put(systemMessage);
            messages.put(userMessage);
            
            jsonBody.put("messages", messages);
            jsonBody.put("temperature", 0.3);
            jsonBody.put("max_tokens", 1024);
            
            RequestBody body = RequestBody.create(jsonBody.toString(), JSON);
            Request request = new Request.Builder()
                    .url(API_BASE_URL)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer " + secureConfig.getApiKey())
                    .post(body)
                    .build();
            
            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e(TAG, "API 호출 실패: " + e.getMessage());
                    callback.onFailure("API 호출 실패: " + e.getMessage());
                }
                
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String responseBody = response.body().string();
                    if (!response.isSuccessful()) {
                        Log.e(TAG, "API 오류 응답: " + responseBody);
                        callback.onFailure("API 오류: " + response.code());
                        return;
                    }
                    
                    try {
                        JSONObject jsonResponse = new JSONObject(responseBody);
                        JSONArray choices = jsonResponse.getJSONArray("choices");
                        if (choices.length() > 0) {
                            JSONObject choice = choices.getJSONObject(0);
                            JSONObject message = choice.getJSONObject("message");
                            String content = message.getString("content").trim();
                            
                            // 검증 결과 파싱
                            boolean isSuccessful = content.toLowerCase().startsWith("success");
                            String feedback = content.contains(":") ? content.substring(content.indexOf(":") + 1).trim() : content;
                            
                            callback.onVerificationResult(isSuccessful, feedback);
                        } else {
                            callback.onFailure("응답에서 선택 항목을 찾을 수 없습니다");
                        }
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON 파싱 오류: " + e.getMessage());
                        callback.onFailure("응답 파싱 오류: " + e.getMessage());
                    }
                }
            });
            
        } catch (JSONException e) {
            Log.e(TAG, "JSON 생성 오류: " + e.getMessage());
            callback.onFailure("요청 생성 오류: " + e.getMessage());
        }
    }
    
    // 응답에서 계획을 개별 단계로 파싱
    private List<String> parsePlans(String content) {
        List<String> plans = new ArrayList<>();
        String[] lines = content.split("\n");
        
        for (String line : lines) {
            line = line.trim();
            if (line.matches("\\d+\\..*")) {
                plans.add(line);
            }
        }
        
        return plans;
    }
    
    // 응답에서 코드 부분 추출
    private String extractCodeFromResponse(String content) {
        // 코드 블록이 있는 경우
        if (content.contains("```javascript")) {
            int start = content.indexOf("```javascript") + "```javascript".length();
            int end = content.indexOf("```", start);
            if (end > start) {
                return content.substring(start, end).trim();
            }
        } else if (content.contains("```")) {
            int start = content.indexOf("```") + "```".length();
            int end = content.indexOf("```", start);
            if (end > start) {
                return content.substring(start, end).trim();
            }
        }
        
        // 코드 블록이 없는 경우 전체 내용 반환
        return content.trim();
    }
} 