package com.ezreal12.patnerbrower.config;

import android.content.Context;
import android.util.Log;

public class SecureConfig {
    private static final String TAG = "SecureConfig";
    
    // API key is supplied at runtime via the ARLIAI_API_KEY environment variable (never hardcode).
    private static final String API_KEY = System.getenv("ARLIAI_API_KEY");
    private static final String MODEL = "Qwen2.5-32B-Instruct";
    
    public SecureConfig(Context context) {
        // 초기화 코드 (이제 간단해짐)
    }
    
    // API 키 가져오기
    public String getApiKey() {
        return API_KEY;
    }
    
    // 모델 이름 가져오기
    public String getModel() {
        return MODEL;
    }
    
    // API 키가 설정되어 있는지 확인
    public boolean isApiKeySet() {
        return API_KEY != null && !API_KEY.isEmpty();
    }
} 