# PatnerBrower LLM 통합 개발 문서

## 개요
이 문서는 PatnerBrower 앱에 구현된 LLM(Large Language Model) 통합 기능에 대한 기술적인 설명입니다. 이 기능은 사용자가 입력한 자연어 지시를 LLM 모델을 통해 처리하고, 생성된 계획에 따라 웹 브라우저를 자동으로 제어합니다.

## 아키텍처
LLM 통합 기능은 다음과 같은 구성 요소로 이루어져 있습니다:

1. **SecureConfig**: API 키와 모델 설정을 안전하게 관리하는 클래스
2. **LlmApiService**: LLM API와 통신하는 서비스 클래스
3. **PlanExecutor**: LLM이 생성한 계획을 실행하는 매니저 클래스
4. **ApiSettingsActivity**: API 설정을 관리하는 화면
5. **MainActivity**: 메인 UI 및 웹뷰를 관리하는 화면

## 주요 기능

### 1. 보안 설정 관리 (SecureConfig)
- 안드로이드 EncryptedSharedPreferences를 사용하여 API 키를 안전하게 저장
- 기기의 키 저장소(KeyStore)를 활용한 암호화 적용
- 모델 설정 저장 및 관리

### 2. LLM API 통신 (LlmApiService)
- OkHttp 라이브러리를 사용한 API 통신
- 두 가지 주요 API 호출 구현:
  - `generatePlan()`: 사용자 지시에 따른 단계별 계획 생성
  - `generateCodeForPlan()`: 단계별 계획을 실행하기 위한 JavaScript 코드 생성
- 응답 처리 및 파싱 로직

### 3. 계획 실행 (PlanExecutor)
- 생성된 계획을 순차적으로 실행하는 관리 로직
- 각 단계별 상태 관리 및 이벤트 발생
- 웹뷰에서 JavaScript 코드 실행
- 진행 상황 모니터링

### 4. API 설정 화면 (ApiSettingsActivity)
- 사용자 친화적인 API 키 입력 인터페이스
- 모델 선택 UI
- 설정 저장 기능

### 5. 사용자 인터페이스
- 지시 입력 다이얼로그
- 실행 상태 모니터링 다이얼로그
- 진행 상황 시각화

## 상세 구현

### 1. API 키 암호화 저장
```java
// SecureConfig.java
private SharedPreferences createEncryptedPreferences(Context context) {
    try {
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                MasterKey.DEFAULT_MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        
        MasterKey masterKey = new MasterKey.Builder(context)
                .setKeyGenParameterSpec(spec)
                .build();
        
        return EncryptedSharedPreferences.create(
                context,
                PREF_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        );
    } catch (GeneralSecurityException | IOException e) {
        // 오류 처리 로직...
    }
}
```

### 2. 계획 생성 API 호출
```java
// LlmApiService.java
public void generatePlan(String userInstruction, LlmPlanCallback callback) {
    // API 호출 준비 (JSON 생성, 헤더 설정 등)
    
    RequestBody body = RequestBody.create(jsonBody.toString(), JSON);
    Request request = new Request.Builder()
            .url(API_BASE_URL)
            .addHeader("Content-Type", "application/json")
            .addHeader("Authorization", "Bearer " + secureConfig.getApiKey())
            .post(body)
            .build();
    
    // 비동기 API 호출 및 응답 처리
    client.newCall(request).enqueue(new Callback() {
        // onResponse, onFailure 구현...
    });
}
```

### 3. 계획 실행 프로세스
```java
// PlanExecutor.java
private void executeNextPlan() {
    // 현재 계획 가져오기
    String currentPlan = plans.get(currentPlanIndex);
    
    // 현재 HTML 내용 가져오기
    webView.evaluateJavascript(
            "(function() { return document.documentElement.outerHTML; })();",
            html -> {
                // HTML 처리
                String formattedHtml = formatHtml(html);
                
                // LLM에 HTML과 계획을 전달하여 JavaScript 코드 생성
                apiService.generateCodeForPlan(currentPlan, formattedHtml, 
                    new LlmApiService.LlmCodeCallback() {
                        // 코드 생성 후 실행 로직...
                    });
            });
}
```

### 4. 사용자 인터페이스 업데이트
```java
// MainActivity.java
private void updateExecutionUI(String plan, int currentStep, int totalSteps, boolean isComplete) {
    // 진행 상태 UI 업데이트
    progressBar.setMax(totalSteps);
    progressBar.setProgress(currentStep);
    
    // 텍스트 업데이트
    textViewProgress.setText(currentStep + "/" + totalSteps + " 단계");
    
    if (isComplete) {
        // 완료된 단계 표시
    } else {
        // 실행 중인 단계 표시
    }
}
```

## 사용된 프롬프트 전략

### 1. 계획 생성 프롬프트
- 시스템 프롬프트: 웹 브라우저 제어 전문가 역할 지정
- 구조화된 계획 요청: 단계별 번호 매김, 간결하고 명확한 지시
- 불필요한 설명 제거 요청

### 2. 코드 생성 프롬프트
- 시스템 프롬프트: 웹 자동화 코드 생성 전문가 역할 지정
- HTML 컨텍스트 제공: 현재 페이지의 HTML을 제공하여 정확한 코드 생성 유도
- 명확한 포맷 요청: JavaScript 코드만 반환하고 설명 제외
- 독립적 실행 가능성 강조: 외부 라이브러리 의존성 없이 WebView에서 실행 가능해야 함

## 주의사항 및 한계점
1. **API 키 보안**: 암호화된 저장에도 불구하고 루팅된 기기에서는 키가 노출될 가능성 있음
2. **HTML 크기 제한**: 매우 큰 HTML 페이지의 경우 전체를 LLM에 전송하기 어려움 (10,000자로 제한)
3. **모델 한계**: 복잡한 웹 페이지 구조나 동적 콘텐츠에 대응하는 능력은 사용 모델에 따라 다름
4. **자동화 방지**: 일부 웹사이트의 봇 방지 메커니즘이 자동화를 차단할 수 있음

## 향후 개선 사항
1. **웹페이지 분석 개선**: HTML 전체 대신 중요 요소만 추출하여 전송하는 방식 도입
2. **사용자 피드백 통합**: 실패한 단계에 대한 사용자 피드백을 통해 재시도 메커니즘 구현
3. **작업 기록 관리**: 자주 사용하는 작업을 저장하고 재사용할 수 있는 기능
4. **오프라인 계획 캐싱**: 비슷한 작업에 대한 계획을 캐싱하여 API 호출 최소화

## 결론
PatnerBrower의 LLM 통합 기능은 사용자가 자연어로 웹 브라우저를 제어할 수 있는 혁신적인 방법을 제공합니다. 보안을 고려한 API 키 관리, 단계적인 계획 실행, 그리고 실시간 진행 상황 모니터링을 통해 사용자 친화적인 웹 자동화 경험을 구현했습니다. 